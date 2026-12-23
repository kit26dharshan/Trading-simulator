package com.tradingsimulator.simulator;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tradingsimulator.config.SimulatorProperties;
import com.tradingsimulator.dto.IndicatorDtos.IndicatorPointDto;
import com.tradingsimulator.dto.MlDtos.TrainModelRequest;
import com.tradingsimulator.dto.TradingDtos.*;
import com.tradingsimulator.entity.*;
import com.tradingsimulator.exception.BusinessValidationException;
import com.tradingsimulator.exception.ResourceNotFoundException;
import com.tradingsimulator.indicator.TechnicalIndicatorService;
import com.tradingsimulator.ml.DecisionTreeService;
import com.tradingsimulator.portfolio.PortfolioService;
import com.tradingsimulator.repository.SimulationRunRepository;
import com.tradingsimulator.repository.TradeRepository;
import com.tradingsimulator.signal.SignalGenerationService;
import com.tradingsimulator.stock.StockDataService;
import com.tradingsimulator.util.MoneyUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Service
public class BacktestService {

    private final StockDataService stockDataService;
    private final TechnicalIndicatorService indicatorService;
    private final DecisionTreeService decisionTreeService;
    private final SignalGenerationService signalService;
    private final PortfolioService portfolioService;
    private final SimulationRunRepository simRepo;
    private final TradeRepository tradeRepo;
    private final SimulatorProperties props;
    private final ObjectMapper objectMapper;

    public BacktestService(StockDataService stockDataService,
                           TechnicalIndicatorService indicatorService,
                           DecisionTreeService decisionTreeService,
                           SignalGenerationService signalService,
                           PortfolioService portfolioService,
                           SimulationRunRepository simRepo,
                           TradeRepository tradeRepo,
                           SimulatorProperties props,
                           ObjectMapper objectMapper) {
        this.stockDataService = stockDataService;
        this.indicatorService = indicatorService;
        this.decisionTreeService = decisionTreeService;
        this.signalService = signalService;
        this.portfolioService = portfolioService;
        this.simRepo = simRepo;
        this.tradeRepo = tradeRepo;
        this.props = props;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public SimulationRunDto runBacktest(SimulationRequest req) {
        StockInstrument stock = stockDataService.requireStock(req.stockId());
        int shortP = req.shortSmaPeriod() != null ? req.shortSmaPeriod() : props.getDefaultShortSma();
        int longP = req.longSmaPeriod() != null ? req.longSmaPeriod() : props.getDefaultLongSma();
        indicatorService.validatePeriods(shortP, longP);

        BigDecimal initialBalance = MoneyUtil.money4(
                req.initialBalance() != null ? req.initialBalance() : props.getDefaultInitialCash());
        BigDecimal feePct = MoneyUtil.money4(
                req.feePercent() != null ? req.feePercent() : props.getDefaultFeePercent());
        BigDecimal slipPct = MoneyUtil.money4(
                req.slippagePercent() != null ? req.slippagePercent() : props.getDefaultSlippagePercent());
        BigDecimal allocPct = MoneyUtil.money4(
                req.allocationPercent() != null ? req.allocationPercent() : new BigDecimal("100.00"));
        StrategyType strategy = req.strategyType() != null ? req.strategyType() : StrategyType.SMA_AND_DECISION_TREE;

        List<StockPrice> allPrices = stockDataService.fetchPriceEntities(stock.getId(), null, null);
        if (allPrices.size() < longP + 2) {
            throw new BusinessValidationException("Insufficient historical data for backtesting. Found "
                    + allPrices.size() + " record(s), need at least " + (longP + 2) + ".");
        }

        List<IndicatorPointDto> allIndicators = indicatorService.computeIndicators(allPrices, shortP, longP);

        TradingModel model = null;
        Map<LocalDate, DecisionTreeService.PredictionOutput> mlPredictions = Map.of();
        LocalDate outOfSampleStart = null;

        if (strategy == StrategyType.SMA_AND_DECISION_TREE) {
            Optional<TradingModel> existingModel = decisionTreeService.findLatestTrainedModel(stock.getId());
            if (existingModel.isPresent()
                    && existingModel.get().getShortSmaPeriod() == shortP
                    && existingModel.get().getLongSmaPeriod() == longP) {
                model = existingModel.get();
            } else {
                // Train a fresh J48 model with matching SMA periods so backtest stays consistent
                double threshold = req.returnThresholdPercent() != null
                        ? req.returnThresholdPercent() : props.getDefaultReturnThresholdPercent();
                double trainRatio = req.trainRatio() != null
                        ? req.trainRatio() : props.getDefaultTrainRatio();
                decisionTreeService.trainAndEvaluate(stock.getId(),
                        new TrainModelRequest(shortP, longP, threshold, trainRatio, 0.25, 3));
                model = decisionTreeService.findLatestTrainedModel(stock.getId()).orElse(null);
            }
            if (model == null) {
                throw new BusinessValidationException(
                        "Decision Tree model could not be trained due to insufficient data. "
                                + "Import more historical records or choose the SMA_ONLY strategy.");
            }
            mlPredictions = decisionTreeService.predictForSeries(model, allIndicators);
            outOfSampleStart = model.getTestStartDate();
        }

        // Determine simulation window: for ML strategy default to strict out-of-sample test period
        LocalDate effectiveStart = req.startDate();
        if (strategy == StrategyType.SMA_AND_DECISION_TREE && outOfSampleStart != null) {
            if (effectiveStart == null || effectiveStart.isBefore(outOfSampleStart)) {
                effectiveStart = outOfSampleStart;
            }
        }
        LocalDate effectiveEnd = req.endDate();

        List<Integer> windowIndices = new ArrayList<>();
        for (int i = 0; i < allPrices.size(); i++) {
            LocalDate d = allPrices.get(i).getPriceDate();
            if ((effectiveStart == null || !d.isBefore(effectiveStart))
                    && (effectiveEnd == null || !d.isAfter(effectiveEnd))) {
                windowIndices.add(i);
            }
        }
        if (windowIndices.size() < 2) {
            throw new BusinessValidationException(
                    "Selected backtest date range contains fewer than 2 trading days. Please widen the date range.");
        }

        int firstIdx = windowIndices.get(0);
        int lastIdx = windowIndices.get(windowIndices.size() - 1);
        LocalDate actualStart = allPrices.get(firstIdx).getPriceDate();
        LocalDate actualEnd = allPrices.get(lastIdx).getPriceDate();

        // Check execution price basis disclosure
        boolean usedOpenCount = false;
        boolean usedCloseFallback = false;

        BigDecimal cash = initialBalance;
        int shares = 0;
        BigDecimal avgCost = BigDecimal.ZERO;
        BigDecimal realizedPnlTotal = BigDecimal.ZERO;
        int buyCount = 0;
        int sellCount = 0;
        int completedTrades = 0;
        int winningTrades = 0;
        int losingTrades = 0;
        double sumTradeReturns = 0.0;

        double peakEquity = initialBalance.doubleValue();
        double maxDrawdownPct = 0.0;

        BigDecimal firstClose = allPrices.get(firstIdx).getAnalysisPrice();
        BigDecimal buyHoldShares = initialBalance.divide(firstClose, 6, RoundingMode.HALF_UP);

        List<EquityPointDto> equityCurve = new ArrayList<>();
        List<Trade> simTrades = new ArrayList<>();

        // Strict causal loop: signal computed at bar t close -> executed at bar t+1 open (or close fallback)
        SignalType pendingSignal = null;
        LocalDate pendingSignalDate = null;

        for (int i = firstIdx; i <= lastIdx; i++) {
            StockPrice bar = allPrices.get(i);
            IndicatorPointDto ind = allIndicators.get(i);
            String executedSideToday = null;

            // 1. Execute any pending signal from previous bar's close at TODAY's open (or close fallback)
            if (pendingSignal != null && pendingSignal != SignalType.HOLD) {
                BigDecimal rawFill;
                String basisNote;
                if (bar.getOpenPrice() != null && bar.getOpenPrice().compareTo(BigDecimal.ZERO) > 0) {
                    rawFill = bar.getOpenPrice();
                    basisNote = "Next-bar Open";
                    usedOpenCount = true;
                } else {
                    rawFill = bar.getAnalysisPrice();
                    basisNote = "Next-bar Close (Open unavailable)";
                    usedCloseFallback = true;
                }

                if (pendingSignal == SignalType.BUY && shares == 0) {
                    BigDecimal budget = cash.multiply(allocPct).divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
                    BigDecimal slipPerShare = rawFill.multiply(slipPct).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
                    BigDecimal execPrice = rawFill.add(slipPerShare).setScale(6, RoundingMode.HALF_UP);
                    BigDecimal unitCostWithFee = execPrice.multiply(
                            BigDecimal.ONE.add(feePct.divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP)));
                    int qty = unitCostWithFee.compareTo(BigDecimal.ZERO) > 0
                            ? budget.divide(unitCostWithFee, 0, RoundingMode.DOWN).intValue()
                            : 0;

                    // Ensure cash never goes negative after rounding
                    while (qty > 0) {
                        BigDecimal gross = execPrice.multiply(BigDecimal.valueOf(qty)).setScale(4, RoundingMode.HALF_UP);
                        BigDecimal fee = MoneyUtil.percentOf(gross, feePct);
                        BigDecimal total = gross.add(fee);
                        if (total.compareTo(cash) <= 0) {
                            cash = cash.subtract(total).setScale(4, RoundingMode.HALF_UP);
                            shares = qty;
                            avgCost = total.divide(BigDecimal.valueOf(qty), 6, RoundingMode.HALF_UP);
                            buyCount++;
                            executedSideToday = "BUY";

                            Trade t = new Trade();
                            t.setStock(stock);
                            t.setSide(TradeSide.BUY);
                            t.setTradeDate(bar.getPriceDate());
                            t.setQuantity(qty);
                            t.setExecutionPrice(execPrice);
                            t.setGrossAmount(gross);
                            t.setFeeAmount(fee);
                            t.setSlippageAmount(slipPerShare.multiply(BigDecimal.valueOf(qty)).setScale(4, RoundingMode.HALF_UP));
                            t.setTotalAmount(total);
                            t.setSource(TradeSource.BACKTEST);
                            t.setSignalDate(pendingSignalDate);
                            t.setNotes("Signal on " + pendingSignalDate + " executed at " + basisNote);
                            simTrades.add(t);
                            break;
                        }
                        qty--;
                    }
                } else if (pendingSignal == SignalType.SELL && shares > 0) {
                    int qty = shares;
                    BigDecimal slipPerShare = rawFill.multiply(slipPct).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
                    BigDecimal execPrice = rawFill.subtract(slipPerShare).max(new BigDecimal("0.0001")).setScale(6, RoundingMode.HALF_UP);
                    BigDecimal gross = execPrice.multiply(BigDecimal.valueOf(qty)).setScale(4, RoundingMode.HALF_UP);
                    BigDecimal fee = MoneyUtil.percentOf(gross, feePct);
                    BigDecimal netProceeds = gross.subtract(fee).setScale(4, RoundingMode.HALF_UP);
                    BigDecimal costBasis = avgCost.multiply(BigDecimal.valueOf(qty)).setScale(4, RoundingMode.HALF_UP);
                    BigDecimal pnl = netProceeds.subtract(costBasis).setScale(4, RoundingMode.HALF_UP);
                    double retPct = costBasis.compareTo(BigDecimal.ZERO) > 0
                            ? MoneyUtil.round2(pnl.divide(costBasis, 6, RoundingMode.HALF_UP).doubleValue() * 100.0)
                            : 0.0;

                    cash = cash.add(netProceeds).setScale(4, RoundingMode.HALF_UP);
                    realizedPnlTotal = realizedPnlTotal.add(pnl).setScale(4, RoundingMode.HALF_UP);
                    shares = 0;
                    avgCost = BigDecimal.ZERO;
                    sellCount++;
                    completedTrades++;
                    sumTradeReturns += retPct;
                    if (pnl.compareTo(BigDecimal.ZERO) > 0) winningTrades++;
                    else losingTrades++;
                    executedSideToday = "SELL";

                    Trade t = new Trade();
                    t.setStock(stock);
                    t.setSide(TradeSide.SELL);
                    t.setTradeDate(bar.getPriceDate());
                    t.setQuantity(qty);
                    t.setExecutionPrice(execPrice);
                    t.setGrossAmount(gross);
                    t.setFeeAmount(fee);
                    t.setSlippageAmount(slipPerShare.multiply(BigDecimal.valueOf(qty)).setScale(4, RoundingMode.HALF_UP));
                    t.setTotalAmount(netProceeds);
                    t.setRealizedPnl(pnl);
                    t.setTradeReturnPercent(retPct);
                    t.setSource(TradeSource.BACKTEST);
                    t.setSignalDate(pendingSignalDate);
                    t.setNotes("Signal on " + pendingSignalDate + " executed at " + basisNote);
                    simTrades.add(t);
                }
            }

            // 2. Compute TODAY's end-of-bar signal (strictly using data available on or before bar i)
            SignalType todaySignal;
            if (strategy == StrategyType.SMA_ONLY) {
                if (ind.maTrend() == TrendType.BULLISH) todaySignal = SignalType.BUY;
                else if (ind.maTrend() == TrendType.BEARISH) todaySignal = SignalType.SELL;
                else todaySignal = SignalType.HOLD;
            } else {
                DecisionTreeService.PredictionOutput pred = mlPredictions.get(bar.getPriceDate());
                PriceDirection dir = pred != null ? pred.direction() : PriceDirection.UNAVAILABLE;
                todaySignal = signalService.combineSignal(ind.maTrend(), dir, shortP, longP, model != null).signal();
            }

            pendingSignal = todaySignal;
            pendingSignalDate = bar.getPriceDate();

            // 3. Mark-to-market equity at bar close
            BigDecimal closePrice = bar.getAnalysisPrice();
            BigDecimal holdingsVal = closePrice.multiply(BigDecimal.valueOf(shares));
            BigDecimal equity = cash.add(holdingsVal);
            double eqVal = equity.doubleValue();
            if (eqVal > peakEquity) peakEquity = eqVal;
            double dd = peakEquity > 0 ? ((peakEquity - eqVal) / peakEquity) * 100.0 : 0.0;
            if (dd > maxDrawdownPct) maxDrawdownPct = dd;

            double buyHoldVal = buyHoldShares.multiply(closePrice).doubleValue();
            equityCurve.add(new EquityPointDto(
                    bar.getPriceDate(),
                    MoneyUtil.round2(eqVal),
                    MoneyUtil.round2(cash.doubleValue()),
                    MoneyUtil.round2(holdingsVal.doubleValue()),
                    MoneyUtil.round2(buyHoldVal),
                    MoneyUtil.round2(closePrice.doubleValue()),
                    todaySignal.name(),
                    executedSideToday
            ));
        }

        BigDecimal lastClose = allPrices.get(lastIdx).getAnalysisPrice();
        BigDecimal finalHoldingsValue = lastClose.multiply(BigDecimal.valueOf(shares)).setScale(4, RoundingMode.HALF_UP);
        BigDecimal unrealizedPnl = shares > 0
                ? finalHoldingsValue.subtract(avgCost.multiply(BigDecimal.valueOf(shares))).setScale(4, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        BigDecimal endingValue = cash.add(finalHoldingsValue).setScale(4, RoundingMode.HALF_UP);
        BigDecimal totalPnl = endingValue.subtract(initialBalance).setScale(4, RoundingMode.HALF_UP);
        double totalReturnPct = initialBalance.compareTo(BigDecimal.ZERO) > 0
                ? MoneyUtil.round2(totalPnl.divide(initialBalance, 6, RoundingMode.HALF_UP).doubleValue() * 100.0)
                : 0.0;
        Double buyAndHoldReturn = firstClose.compareTo(BigDecimal.ZERO) > 0
                ? MoneyUtil.round2(((lastClose.doubleValue() - firstClose.doubleValue()) / firstClose.doubleValue()) * 100.0)
                : null;

        double winRate = completedTrades > 0 ? MoneyUtil.round2((winningTrades * 100.0) / completedTrades) : 0.0;
        double avgTradeRet = completedTrades > 0 ? MoneyUtil.round2(sumTradeReturns / completedTrades) : 0.0;

        String execBasis = usedOpenCount && usedCloseFallback
                ? "Next-bar Open price (with Close fallback where Open missing)"
                : usedCloseFallback
                ? "Next-bar Close price (Open price unavailable in CSV)"
                : "Next-bar Open price";

        SimulationRun run = new SimulationRun();
        run.setStock(stock);
        run.setModel(model);
        run.setStrategyType(strategy);
        run.setStartDate(actualStart);
        run.setEndDate(actualEnd);
        run.setShortSmaPeriod(shortP);
        run.setLongSmaPeriod(longP);
        run.setInitialBalance(initialBalance);
        run.setEndingValue(endingValue);
        run.setFinalCash(cash);
        run.setFinalHoldingsQty(shares);
        run.setFinalHoldingsValue(finalHoldingsValue);
        run.setRealizedPnl(realizedPnlTotal);
        run.setUnrealizedPnl(unrealizedPnl);
        run.setTotalPnl(totalPnl);
        run.setTotalReturnPercent(totalReturnPct);
        run.setBuyAndHoldReturnPercent(buyAndHoldReturn);
        run.setBuyCount(buyCount);
        run.setSellCount(sellCount);
        run.setCompletedTrades(completedTrades);
        run.setWinningTrades(winningTrades);
        run.setLosingTrades(losingTrades);
        run.setWinRatePercent(winRate);
        run.setMaxDrawdownPercent(MoneyUtil.round2(maxDrawdownPct));
        run.setAvgTradeReturnPercent(avgTradeRet);
        run.setFeePercent(feePct);
        run.setSlippagePercent(slipPct);
        run.setAllocationPercent(allocPct);
        run.setExecutionPriceBasis(execBasis);
        run.setNotes(strategy == StrategyType.SMA_AND_DECISION_TREE
                ? "SIMULATION ONLY (Out-of-sample J48 test period starting " + actualStart
                + "). Signals computed at bar close and executed on next trading day. Past simulated results do not predict future performance."
                : "SIMULATION ONLY (SMA crossover strategy from " + actualStart + " to " + actualEnd
                + "). Signals computed at bar close and executed on next trading day. Past simulated results do not predict future performance.");

        try {
            run.setEquityCurveJson(objectMapper.writeValueAsString(equityCurve));
        } catch (Exception ex) {
            run.setEquityCurveJson("[]");
        }

        run = simRepo.save(run);
        for (Trade t : simTrades) {
            t.setSimulationRun(run);
        }
        tradeRepo.saveAll(simTrades);

        return toDto(run, equityCurve, simTrades.stream().map(portfolioService::toTradeDto).toList());
    }

    @Transactional(readOnly = true)
    public List<SimulationRunDto> listSimulations(Long stockId) {
        List<SimulationRun> runs = stockId != null
                ? simRepo.findByStockIdOrderByCreatedAtDescIdDesc(stockId)
                : simRepo.findAllByOrderByCreatedAtDescIdDesc();
        return runs.stream().map(r -> toDto(r, List.of(), List.of())).toList();
    }

    @Transactional(readOnly = true)
    public SimulationRunDto getSimulation(Long id) {
        SimulationRun run = simRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Simulation run not found with ID: " + id));
        List<EquityPointDto> curve = readCurve(run.getEquityCurveJson());
        List<TradeDto> trades = tradeRepo.findBySimulationRunIdOrderByTradeDateAscIdAsc(run.getId()).stream()
                .map(portfolioService::toTradeDto)
                .toList();
        return toDto(run, curve, trades);
    }

    @Transactional(readOnly = true)
    public Optional<SimulationRunDto> getLatestSimulation(Long stockId) {
        List<SimulationRun> runs = stockId != null
                ? simRepo.findByStockIdOrderByCreatedAtDescIdDesc(stockId)
                : simRepo.findAllByOrderByCreatedAtDescIdDesc();
        if (runs.isEmpty()) return Optional.empty();
        SimulationRun run = runs.get(0);
        return Optional.of(toDto(run, readCurve(run.getEquityCurveJson()), List.of()));
    }

    private List<EquityPointDto> readCurve(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private SimulationRunDto toDto(SimulationRun r, List<EquityPointDto> curve, List<TradeDto> trades) {
        return new SimulationRunDto(
                r.getId(),
                r.getStock().getId(),
                r.getStock().getSymbol(),
                r.getModel() != null ? r.getModel().getId() : null,
                r.getStrategyType(),
                r.getStartDate(),
                r.getEndDate(),
                r.getShortSmaPeriod(),
                r.getLongSmaPeriod(),
                MoneyUtil.money(r.getInitialBalance()),
                MoneyUtil.money(r.getEndingValue()),
                MoneyUtil.money(r.getFinalCash()),
                r.getFinalHoldingsQty(),
                MoneyUtil.money(r.getFinalHoldingsValue()),
                MoneyUtil.money(r.getRealizedPnl()),
                MoneyUtil.money(r.getUnrealizedPnl()),
                MoneyUtil.money(r.getTotalPnl()),
                r.getTotalReturnPercent(),
                r.getBuyAndHoldReturnPercent(),
                r.getBuyCount(),
                r.getSellCount(),
                r.getCompletedTrades(),
                r.getWinningTrades(),
                r.getLosingTrades(),
                r.getWinRatePercent(),
                r.getMaxDrawdownPercent(),
                r.getAvgTradeReturnPercent(),
                r.getFeePercent(),
                r.getSlippagePercent(),
                r.getAllocationPercent(),
                r.getExecutionPriceBasis(),
                r.getNotes(),
                curve,
                trades,
                r.getCreatedAt()
        );
    }
}
