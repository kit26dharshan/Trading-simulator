package com.tradingsimulator.report;

import com.tradingsimulator.dto.TradingDtos.EquityPointDto;
import com.tradingsimulator.dto.TradingDtos.PerformanceReportDto;
import com.tradingsimulator.dto.TradingDtos.PortfolioDto;
import com.tradingsimulator.dto.TradingDtos.SimulationRunDto;
import com.tradingsimulator.entity.Trade;
import com.tradingsimulator.entity.TradeSide;
import com.tradingsimulator.entity.VirtualPortfolio;
import com.tradingsimulator.portfolio.PortfolioService;
import com.tradingsimulator.repository.SimulationRunRepository;
import com.tradingsimulator.repository.StockInstrumentRepository;
import com.tradingsimulator.repository.TradeRepository;
import com.tradingsimulator.simulator.BacktestService;
import com.tradingsimulator.util.MoneyUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Service
public class ReportService {

    private final PortfolioService portfolioService;
    private final BacktestService backtestService;
    private final TradeRepository tradeRepo;
    private final StockInstrumentRepository stockRepo;
    private final SimulationRunRepository simRepo;

    public ReportService(PortfolioService portfolioService,
                         BacktestService backtestService,
                         TradeRepository tradeRepo,
                         StockInstrumentRepository stockRepo,
                         SimulationRunRepository simRepo) {
        this.portfolioService = portfolioService;
        this.backtestService = backtestService;
        this.tradeRepo = tradeRepo;
        this.stockRepo = stockRepo;
        this.simRepo = simRepo;
    }

    @Transactional(readOnly = true)
    public PerformanceReportDto getPerformanceReport(Long stockId) {
        PortfolioDto portfolio = portfolioService.getPortfolioSnapshot();
        VirtualPortfolio vp = portfolioService.getOrCreateDefaultPortfolio();
        List<Trade> trades = tradeRepo.findByPortfolioIdAndSimulationRunIsNullOrderByTradeDateDescIdDesc(vp.getId());

        int buyCount = 0;
        int sellCount = 0;
        int completed = 0;
        int winning = 0;
        int losing = 0;
        double sumRet = 0.0;

        for (Trade t : trades) {
            if (t.getSide() == TradeSide.BUY) {
                buyCount++;
            } else {
                sellCount++;
                if (t.getRealizedPnl() != null) {
                    completed++;
                    if (t.getRealizedPnl().compareTo(BigDecimal.ZERO) > 0) winning++;
                    else losing++;
                    if (t.getTradeReturnPercent() != null) sumRet += t.getTradeReturnPercent();
                }
            }
        }

        double winRate = completed > 0 ? MoneyUtil.round2((winning * 100.0) / completed) : 0.0;
        double avgRet = completed > 0 ? MoneyUtil.round2(sumRet / completed) : 0.0;

        Optional<SimulationRunDto> latestSim = backtestService.getLatestSimulation(stockId);
        List<EquityPointDto> curve = latestSim.map(SimulationRunDto::equityCurve).orElse(List.of());
        double maxDd = latestSim.map(SimulationRunDto::maxDrawdownPercent).orElse(0.0);
        Long simId = latestSim.map(SimulationRunDto::id).orElse(null);

        return new PerformanceReportDto(
                portfolio.initialCash(),
                portfolio.totalPortfolioValue(),
                portfolio.cashBalance(),
                portfolio.holdingsValue(),
                portfolio.realizedPnl(),
                portfolio.unrealizedPnl(),
                portfolio.totalPnl(),
                portfolio.totalReturnPercent(),
                trades.size(),
                buyCount,
                sellCount,
                completed,
                winning,
                losing,
                winRate,
                maxDd,
                avgRet,
                (int) stockRepo.count(),
                (int) simRepo.count(),
                simId,
                curve
        );
    }

    @Transactional(readOnly = true)
    public List<EquityPointDto> getEquityCurve(Long stockId, Long simulationId) {
        if (simulationId != null) {
            return backtestService.getSimulation(simulationId).equityCurve();
        }
        return backtestService.getLatestSimulation(stockId)
                .map(SimulationRunDto::equityCurve)
                .orElse(List.of());
    }
}
