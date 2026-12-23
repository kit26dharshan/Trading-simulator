package com.tradingsimulator.portfolio;

import com.tradingsimulator.config.SimulatorProperties;
import com.tradingsimulator.dto.TradingDtos.*;
import com.tradingsimulator.entity.*;
import com.tradingsimulator.exception.BusinessValidationException;
import com.tradingsimulator.repository.PortfolioHoldingRepository;
import com.tradingsimulator.repository.StockPriceRepository;
import com.tradingsimulator.repository.TradeRepository;
import com.tradingsimulator.repository.VirtualPortfolioRepository;
import com.tradingsimulator.stock.StockDataService;
import com.tradingsimulator.util.InputSanitizer;
import com.tradingsimulator.util.MoneyUtil;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class PortfolioService {

    public static final String DEFAULT_PORTFOLIO_NAME = "DEFAULT";

    private final VirtualPortfolioRepository portfolioRepo;
    private final PortfolioHoldingRepository holdingRepo;
    private final TradeRepository tradeRepo;
    private final StockPriceRepository priceRepo;
    private final StockDataService stockDataService;
    private final SimulatorProperties props;

    public PortfolioService(VirtualPortfolioRepository portfolioRepo,
                            PortfolioHoldingRepository holdingRepo,
                            TradeRepository tradeRepo,
                            StockPriceRepository priceRepo,
                            StockDataService stockDataService,
                            SimulatorProperties props) {
        this.portfolioRepo = portfolioRepo;
        this.holdingRepo = holdingRepo;
        this.tradeRepo = tradeRepo;
        this.priceRepo = priceRepo;
        this.stockDataService = stockDataService;
        this.props = props;
    }

    @Transactional
    public VirtualPortfolio getOrCreateDefaultPortfolio() {
        return portfolioRepo.findByName(DEFAULT_PORTFOLIO_NAME).orElseGet(() -> {
            VirtualPortfolio p = new VirtualPortfolio();
            p.setName(DEFAULT_PORTFOLIO_NAME);
            BigDecimal initial = MoneyUtil.money4(props.getDefaultInitialCash());
            p.setInitialCash(initial);
            p.setCashBalance(initial);
            p.setRealizedPnl(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
            p.setDefaultFeePercent(MoneyUtil.money4(props.getDefaultFeePercent()));
            p.setDefaultSlippagePercent(MoneyUtil.money4(props.getDefaultSlippagePercent()));
            p.setDefaultShortSma(props.getDefaultShortSma());
            p.setDefaultLongSma(props.getDefaultLongSma());
            p.setDefaultReturnThreshold(props.getDefaultReturnThresholdPercent());
            return portfolioRepo.save(p);
        });
    }

    @Transactional
    public PortfolioDto getPortfolioSnapshot() {
        VirtualPortfolio portfolio = getOrCreateDefaultPortfolio();
        List<PortfolioHolding> holdings = holdingRepo.findByPortfolioIdOrderByStockSymbolAsc(portfolio.getId());

        BigDecimal holdingsValue = BigDecimal.ZERO;
        BigDecimal unrealizedTotal = BigDecimal.ZERO;
        List<HoldingDto> holdingDtos = new ArrayList<>();

        for (PortfolioHolding h : holdings) {
            if (h.getQuantity() <= 0) continue;
            StockInstrument stock = h.getStock();
            Optional<StockPrice> latestOpt = priceRepo.findTopByStockIdOrderByPriceDateDesc(stock.getId());
            BigDecimal latestPrice = latestOpt.map(StockPrice::getAnalysisPrice).orElse(h.getAverageCost());
            LocalDate latestDate = latestOpt.map(StockPrice::getPriceDate).orElse(null);

            BigDecimal qtyBd = BigDecimal.valueOf(h.getQuantity());
            BigDecimal mktVal = latestPrice.multiply(qtyBd);
            BigDecimal costBasis = h.getAverageCost().multiply(qtyBd);
            BigDecimal unreal = mktVal.subtract(costBasis);
            double unrealPct = costBasis.compareTo(BigDecimal.ZERO) > 0
                    ? MoneyUtil.round2(unreal.divide(costBasis, 6, RoundingMode.HALF_UP).doubleValue() * 100.0)
                    : 0.0;

            holdingsValue = holdingsValue.add(mktVal);
            unrealizedTotal = unrealizedTotal.add(unreal);

            holdingDtos.add(new HoldingDto(
                    stock.getId(),
                    stock.getSymbol(),
                    stock.getCompanyName(),
                    h.getQuantity(),
                    MoneyUtil.price(h.getAverageCost()),
                    MoneyUtil.price(latestPrice),
                    latestDate,
                    MoneyUtil.money(mktVal),
                    MoneyUtil.money(costBasis),
                    MoneyUtil.money(unreal),
                    unrealPct,
                    MoneyUtil.money(h.getRealizedPnl())
            ));
        }

        BigDecimal cash = portfolio.getCashBalance();
        BigDecimal totalValue = cash.add(holdingsValue);
        BigDecimal realized = portfolio.getRealizedPnl();
        BigDecimal totalPnl = totalValue.subtract(portfolio.getInitialCash());
        double totalReturnPct = portfolio.getInitialCash().compareTo(BigDecimal.ZERO) > 0
                ? MoneyUtil.round2(totalPnl.divide(portfolio.getInitialCash(), 6, RoundingMode.HALF_UP).doubleValue() * 100.0)
                : 0.0;

        List<Trade> allTrades = tradeRepo.findByPortfolioIdAndSimulationRunIsNullOrderByTradeDateDescIdDesc(portfolio.getId());
        int totalTrades = allTrades.size();
        int completedTrades = 0;
        int winningTrades = 0;
        for (Trade t : allTrades) {
            if (t.getSide() == TradeSide.SELL && t.getRealizedPnl() != null) {
                completedTrades++;
                if (t.getRealizedPnl().compareTo(BigDecimal.ZERO) > 0) winningTrades++;
            }
        }
        double winRate = completedTrades > 0 ? MoneyUtil.round2((winningTrades * 100.0) / completedTrades) : 0.0;

        return new PortfolioDto(
                portfolio.getId(),
                portfolio.getName(),
                MoneyUtil.money(portfolio.getInitialCash()),
                MoneyUtil.money(cash),
                MoneyUtil.money(holdingsValue),
                MoneyUtil.money(totalValue),
                MoneyUtil.money(realized),
                MoneyUtil.money(unrealizedTotal),
                MoneyUtil.money(totalPnl),
                totalReturnPct,
                totalTrades,
                completedTrades,
                winningTrades,
                winRate,
                portfolio.getDefaultFeePercent(),
                portfolio.getDefaultSlippagePercent(),
                portfolio.getDefaultShortSma(),
                portfolio.getDefaultLongSma(),
                portfolio.getDefaultReturnThreshold(),
                holdingDtos,
                portfolio.getUpdatedAt()
        );
    }

    @Transactional
    public TradeDto executeBuy(TradeOrderRequest req) {
        validateOrderQuantity(req.quantity());
        VirtualPortfolio portfolio = getOrCreateDefaultPortfolio();
        StockInstrument stock = stockDataService.requireStock(req.stockId());

        StockPrice priceRow = resolvePriceRow(stock.getId(), req.tradeDate());
        LocalDate effectiveDate = priceRow.getPriceDate();
        boolean fromSignal = Boolean.TRUE.equals(req.fromSignal());

        if (fromSignal && req.signalDate() != null) {
            boolean alreadyExecuted = tradeRepo.existsByPortfolioIdAndStockIdAndSideAndSignalDateAndSimulationRunIsNull(
                    portfolio.getId(), stock.getId(), TradeSide.BUY, req.signalDate());
            if (alreadyExecuted) {
                throw new BusinessValidationException("A virtual BUY trade for " + stock.getSymbol()
                        + " signal date " + req.signalDate() + " has already been executed.");
            }
        }

        BigDecimal feePct = req.feePercent() != null ? req.feePercent() : portfolio.getDefaultFeePercent();
        BigDecimal slipPct = req.slippagePercent() != null ? req.slippagePercent() : portfolio.getDefaultSlippagePercent();
        validatePercent(feePct, "Fee percent");
        validatePercent(slipPct, "Slippage percent");

        BigDecimal basePrice = priceRow.getAnalysisPrice();
        BigDecimal slippagePerShare = basePrice.multiply(slipPct).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
        BigDecimal execPrice = basePrice.add(slippagePerShare).setScale(6, RoundingMode.HALF_UP);
        BigDecimal qtyBd = BigDecimal.valueOf(req.quantity());
        BigDecimal grossAmount = execPrice.multiply(qtyBd).setScale(4, RoundingMode.HALF_UP);
        BigDecimal totalSlippage = slippagePerShare.multiply(qtyBd).setScale(4, RoundingMode.HALF_UP);
        BigDecimal feeAmount = MoneyUtil.percentOf(grossAmount, feePct);
        BigDecimal totalCost = grossAmount.add(feeAmount).setScale(4, RoundingMode.HALF_UP);

        if (portfolio.getCashBalance().compareTo(totalCost) < 0) {
            throw new BusinessValidationException(String.format(
                    "Insufficient virtual cash. Required: ₹%s (including ₹%s fee), Available: ₹%s.",
                    MoneyUtil.money(totalCost), MoneyUtil.money(feeAmount), MoneyUtil.money(portfolio.getCashBalance())));
        }

        // Deduct cash (guaranteed non-negative)
        portfolio.setCashBalance(portfolio.getCashBalance().subtract(totalCost).setScale(4, RoundingMode.HALF_UP));
        portfolioRepo.save(portfolio);

        // Update weighted average cost (includes buy fee for accurate tax-basis realized P/L)
        PortfolioHolding holding = holdingRepo.findByPortfolioIdAndStockId(portfolio.getId(), stock.getId())
                .orElseGet(() -> {
                    PortfolioHolding h = new PortfolioHolding();
                    h.setPortfolio(portfolio);
                    h.setStock(stock);
                    h.setQuantity(0);
                    h.setAverageCost(BigDecimal.ZERO);
                    h.setRealizedPnl(BigDecimal.ZERO);
                    return h;
                });

        BigDecimal existingCost = holding.getAverageCost().multiply(BigDecimal.valueOf(holding.getQuantity()));
        int newQty = holding.getQuantity() + req.quantity();
        BigDecimal newAvgCost = existingCost.add(totalCost)
                .divide(BigDecimal.valueOf(newQty), 6, RoundingMode.HALF_UP);
        holding.setQuantity(newQty);
        holding.setAverageCost(newAvgCost);
        holdingRepo.save(holding);

        Trade trade = new Trade();
        trade.setPortfolio(portfolio);
        trade.setStock(stock);
        trade.setSide(TradeSide.BUY);
        trade.setTradeDate(effectiveDate);
        trade.setQuantity(req.quantity());
        trade.setExecutionPrice(execPrice);
        trade.setGrossAmount(grossAmount);
        trade.setFeeAmount(feeAmount);
        trade.setSlippageAmount(totalSlippage);
        trade.setTotalAmount(totalCost);
        trade.setRealizedPnl(null);
        trade.setSource(fromSignal ? TradeSource.SIGNAL_AUTO : TradeSource.MANUAL);
        trade.setSignalDate(fromSignal ? req.signalDate() : null);
        trade.setNotes(InputSanitizer.sanitizeText(req.notes(), 500,
                fromSignal ? "Executed from trading signal" : "Manual virtual BUY order"));
        trade = tradeRepo.save(trade);

        return toTradeDto(trade);
    }

    @Transactional
    public TradeDto executeSell(TradeOrderRequest req) {
        validateOrderQuantity(req.quantity());
        VirtualPortfolio portfolio = getOrCreateDefaultPortfolio();
        StockInstrument stock = stockDataService.requireStock(req.stockId());

        PortfolioHolding holding = holdingRepo.findByPortfolioIdAndStockId(portfolio.getId(), stock.getId())
                .orElseThrow(() -> new BusinessValidationException(
                        "You do not own any shares of " + stock.getSymbol() + ". Short selling is not allowed."));

        if (holding.getQuantity() < req.quantity()) {
            throw new BusinessValidationException(String.format(
                    "Insufficient shares of %s. Requested to sell: %d, Owned: %d. Short selling is not allowed.",
                    stock.getSymbol(), req.quantity(), holding.getQuantity()));
        }

        StockPrice priceRow = resolvePriceRow(stock.getId(), req.tradeDate());
        LocalDate effectiveDate = priceRow.getPriceDate();
        boolean fromSignal = Boolean.TRUE.equals(req.fromSignal());

        if (fromSignal && req.signalDate() != null) {
            boolean alreadyExecuted = tradeRepo.existsByPortfolioIdAndStockIdAndSideAndSignalDateAndSimulationRunIsNull(
                    portfolio.getId(), stock.getId(), TradeSide.SELL, req.signalDate());
            if (alreadyExecuted) {
                throw new BusinessValidationException("A virtual SELL trade for " + stock.getSymbol()
                        + " signal date " + req.signalDate() + " has already been executed.");
            }
        }

        BigDecimal feePct = req.feePercent() != null ? req.feePercent() : portfolio.getDefaultFeePercent();
        BigDecimal slipPct = req.slippagePercent() != null ? req.slippagePercent() : portfolio.getDefaultSlippagePercent();
        validatePercent(feePct, "Fee percent");
        validatePercent(slipPct, "Slippage percent");

        BigDecimal basePrice = priceRow.getAnalysisPrice();
        BigDecimal slippagePerShare = basePrice.multiply(slipPct).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
        BigDecimal execPrice = basePrice.subtract(slippagePerShare).max(new BigDecimal("0.0001")).setScale(6, RoundingMode.HALF_UP);
        BigDecimal qtyBd = BigDecimal.valueOf(req.quantity());
        BigDecimal grossProceeds = execPrice.multiply(qtyBd).setScale(4, RoundingMode.HALF_UP);
        BigDecimal totalSlippage = slippagePerShare.multiply(qtyBd).setScale(4, RoundingMode.HALF_UP);
        BigDecimal feeAmount = MoneyUtil.percentOf(grossProceeds, feePct);
        BigDecimal netProceeds = grossProceeds.subtract(feeAmount).setScale(4, RoundingMode.HALF_UP);

        BigDecimal costBasisSold = holding.getAverageCost().multiply(qtyBd).setScale(4, RoundingMode.HALF_UP);
        BigDecimal realizedPnl = netProceeds.subtract(costBasisSold).setScale(4, RoundingMode.HALF_UP);
        double tradeReturnPct = costBasisSold.compareTo(BigDecimal.ZERO) > 0
                ? MoneyUtil.round2(realizedPnl.divide(costBasisSold, 6, RoundingMode.HALF_UP).doubleValue() * 100.0)
                : 0.0;

        // Update portfolio cash and realized P/L
        portfolio.setCashBalance(portfolio.getCashBalance().add(netProceeds).setScale(4, RoundingMode.HALF_UP));
        portfolio.setRealizedPnl(portfolio.getRealizedPnl().add(realizedPnl).setScale(4, RoundingMode.HALF_UP));
        portfolioRepo.save(portfolio);

        // Update holding
        int remainingQty = holding.getQuantity() - req.quantity();
        holding.setQuantity(remainingQty);
        holding.setRealizedPnl(holding.getRealizedPnl().add(realizedPnl).setScale(4, RoundingMode.HALF_UP));
        if (remainingQty == 0) {
            holding.setAverageCost(BigDecimal.ZERO);
        }
        holdingRepo.save(holding);

        Trade trade = new Trade();
        trade.setPortfolio(portfolio);
        trade.setStock(stock);
        trade.setSide(TradeSide.SELL);
        trade.setTradeDate(effectiveDate);
        trade.setQuantity(req.quantity());
        trade.setExecutionPrice(execPrice);
        trade.setGrossAmount(grossProceeds);
        trade.setFeeAmount(feeAmount);
        trade.setSlippageAmount(totalSlippage);
        trade.setTotalAmount(netProceeds);
        trade.setRealizedPnl(realizedPnl);
        trade.setTradeReturnPercent(tradeReturnPct);
        trade.setSource(fromSignal ? TradeSource.SIGNAL_AUTO : TradeSource.MANUAL);
        trade.setSignalDate(fromSignal ? req.signalDate() : null);
        trade.setNotes(InputSanitizer.sanitizeText(req.notes(), 500,
                fromSignal ? "Executed from trading signal" : "Manual virtual SELL order"));
        trade = tradeRepo.save(trade);

        return toTradeDto(trade);
    }

    @Transactional
    public PortfolioDto resetPortfolio(ResetPortfolioRequest req) {
        VirtualPortfolio portfolio = getOrCreateDefaultPortfolio();
        BigDecimal newInitial = MoneyUtil.money4(req.initialCash());
        if (newInitial.compareTo(new BigDecimal("100.00")) < 0) {
            throw new BusinessValidationException("Initial virtual balance must be at least ₹100.00.");
        }
        tradeRepo.deletePortfolioManualTrades(portfolio.getId());
        holdingRepo.deleteByPortfolioId(portfolio.getId());
        portfolio.setInitialCash(newInitial);
        portfolio.setCashBalance(newInitial);
        portfolio.setRealizedPnl(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
        if (req.defaultFeePercent() != null) {
            portfolio.setDefaultFeePercent(MoneyUtil.money4(req.defaultFeePercent()));
        }
        if (req.defaultSlippagePercent() != null) {
            portfolio.setDefaultSlippagePercent(MoneyUtil.money4(req.defaultSlippagePercent()));
        }
        portfolioRepo.save(portfolio);
        return getPortfolioSnapshot();
    }

    @Transactional
    public PortfolioDto updateSettings(SettingsUpdateRequest req) {
        VirtualPortfolio portfolio = getOrCreateDefaultPortfolio();
        int newShort = req.defaultShortSma() != null ? req.defaultShortSma() : portfolio.getDefaultShortSma();
        int newLong = req.defaultLongSma() != null ? req.defaultLongSma() : portfolio.getDefaultLongSma();
        if (newShort >= newLong) {
            throw new BusinessValidationException("Default Short SMA must be strictly less than Long SMA.");
        }
        if (req.defaultFeePercent() != null) {
            portfolio.setDefaultFeePercent(MoneyUtil.money4(req.defaultFeePercent()));
        }
        if (req.defaultSlippagePercent() != null) {
            portfolio.setDefaultSlippagePercent(MoneyUtil.money4(req.defaultSlippagePercent()));
        }
        portfolio.setDefaultShortSma(newShort);
        portfolio.setDefaultLongSma(newLong);
        if (req.defaultReturnThreshold() != null) {
            portfolio.setDefaultReturnThreshold(req.defaultReturnThreshold());
        }
        portfolioRepo.save(portfolio);
        return getPortfolioSnapshot();
    }

    @Transactional(readOnly = true)
    public PagedTradesDto searchTrades(Long stockId,
                                       TradeSide side,
                                       LocalDate startDate,
                                       LocalDate endDate,
                                       String search,
                                       int page,
                                       int size,
                                       String sortBy,
                                       String sortDir) {
        VirtualPortfolio portfolio = getOrCreateDefaultPortfolio();
        int safePage = Math.max(0, page);
        int safeSize = Math.min(200, Math.max(1, size));
        String allowedSort = switch (sortBy != null ? sortBy : "tradeDate") {
            case "quantity", "executionPrice", "totalAmount", "realizedPnl", "side", "id" -> sortBy;
            default -> "tradeDate";
        };
        Sort.Direction dir = "asc".equalsIgnoreCase(sortDir) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(dir, allowedSort).and(Sort.by(dir, "id")));

        String q = (search == null || search.isBlank()) ? null : search.trim();
        Page<Trade> result = tradeRepo.searchPortfolioTrades(
                portfolio.getId(), stockId, side, startDate, endDate, q, pageable);

        return new PagedTradesDto(
                result.getContent().stream().map(this::toTradeDto).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public String exportTradesCsv(Long stockId, TradeSide side, LocalDate startDate, LocalDate endDate) {
        VirtualPortfolio portfolio = getOrCreateDefaultPortfolio();
        List<Trade> trades = tradeRepo.findAllPortfolioTradesFiltered(
                portfolio.getId(), stockId, side, startDate, endDate);
        StringBuilder sb = new StringBuilder();
        sb.append("Trade ID,Date,Stock Symbol,Side,Quantity,Execution Price,Gross Amount,Fee,Slippage,Total Amount,Realized P/L,Return %,Source,Notes\n");
        for (Trade t : trades) {
            sb.append(t.getId()).append(',')
              .append(t.getTradeDate()).append(',')
              .append(InputSanitizer.escapeCsv(t.getStock().getSymbol())).append(',')
              .append(t.getSide()).append(',')
              .append(t.getQuantity()).append(',')
              .append(MoneyUtil.price(t.getExecutionPrice())).append(',')
              .append(MoneyUtil.money(t.getGrossAmount())).append(',')
              .append(MoneyUtil.money(t.getFeeAmount())).append(',')
              .append(MoneyUtil.money(t.getSlippageAmount())).append(',')
              .append(MoneyUtil.money(t.getTotalAmount())).append(',')
              .append(t.getRealizedPnl() != null ? MoneyUtil.money(t.getRealizedPnl()) : "").append(',')
              .append(t.getTradeReturnPercent() != null ? t.getTradeReturnPercent() : "").append(',')
              .append(t.getSource()).append(',')
              .append(InputSanitizer.escapeCsv(t.getNotes())).append('\n');
        }
        return sb.toString();
    }

    private StockPrice resolvePriceRow(Long stockId, LocalDate requestedDate) {
        if (requestedDate != null) {
            return priceRepo.findTopByStockIdAndPriceDateLessThanEqualOrderByPriceDateDesc(stockId, requestedDate)
                    .orElseThrow(() -> new BusinessValidationException(
                            "No historical price available on or before " + requestedDate + " for this stock."));
        }
        return priceRepo.findTopByStockIdOrderByPriceDateDesc(stockId)
                .orElseThrow(() -> new BusinessValidationException("No historical price data available for this stock."));
    }

    private void validateOrderQuantity(Integer quantity) {
        if (quantity == null || quantity <= 0) {
            throw new BusinessValidationException("Trade quantity must be a positive integer (at least 1 share).");
        }
        if (quantity > 10_000_000) {
            throw new BusinessValidationException("Trade quantity exceeds simulator limit.");
        }
    }

    private void validatePercent(BigDecimal pct, String label) {
        if (pct.compareTo(BigDecimal.ZERO) < 0 || pct.compareTo(BigDecimal.TEN) > 0) {
            throw new BusinessValidationException(label + " must be between 0% and 10%.");
        }
    }

    public TradeDto toTradeDto(Trade t) {
        return new TradeDto(
                t.getId(),
                t.getStock().getId(),
                t.getStock().getSymbol(),
                t.getSide(),
                t.getTradeDate(),
                t.getQuantity(),
                MoneyUtil.price(t.getExecutionPrice()),
                MoneyUtil.money(t.getGrossAmount()),
                MoneyUtil.money(t.getFeeAmount()),
                MoneyUtil.money(t.getSlippageAmount()),
                MoneyUtil.money(t.getTotalAmount()),
                t.getRealizedPnl() != null ? MoneyUtil.money(t.getRealizedPnl()) : null,
                t.getTradeReturnPercent(),
                t.getSource(),
                t.getSignalDate(),
                t.getNotes(),
                t.getExecutedAt()
        );
    }
}
