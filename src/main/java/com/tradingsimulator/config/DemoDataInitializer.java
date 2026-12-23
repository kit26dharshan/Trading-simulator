package com.tradingsimulator.config;

import com.tradingsimulator.dto.MlDtos.TrainModelRequest;
import com.tradingsimulator.dto.StockDtos.StockImportResultDto;
import com.tradingsimulator.dto.TradingDtos.SimulationRequest;
import com.tradingsimulator.entity.StrategyType;
import com.tradingsimulator.ml.DecisionTreeService;
import com.tradingsimulator.portfolio.PortfolioService;
import com.tradingsimulator.repository.StockInstrumentRepository;
import com.tradingsimulator.signal.SignalGenerationService;
import com.tradingsimulator.simulator.BacktestService;
import com.tradingsimulator.stock.StockDataService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.math.BigDecimal;

@Component
public class DemoDataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);

    private final SimulatorProperties props;
    private final StockInstrumentRepository stockRepo;
    private final StockDataService stockDataService;
    private final PortfolioService portfolioService;
    private final DecisionTreeService decisionTreeService;
    private final SignalGenerationService signalService;
    private final BacktestService backtestService;

    public DemoDataInitializer(SimulatorProperties props,
                               StockInstrumentRepository stockRepo,
                               StockDataService stockDataService,
                               PortfolioService portfolioService,
                               DecisionTreeService decisionTreeService,
                               SignalGenerationService signalService,
                               BacktestService backtestService) {
        this.props = props;
        this.stockRepo = stockRepo;
        this.stockDataService = stockDataService;
        this.portfolioService = portfolioService;
        this.decisionTreeService = decisionTreeService;
        this.signalService = signalService;
        this.backtestService = backtestService;
    }

    @Override
    public void run(ApplicationArguments args) {
        // Always ensure default virtual portfolio exists
        portfolioService.getOrCreateDefaultPortfolio();

        if (!props.isSeedDemoData()) {
            return;
        }
        if (stockRepo.count() > 0) {
            log.info("Existing database contains {} stock(s); skipping synthetic demo seed.", stockRepo.count());
            return;
        }

        try {
            ClassPathResource resource = new ClassPathResource(props.getDemoCsvPath());
            if (!resource.exists()) {
                log.warn("Demo CSV resource '{}' not found.", props.getDemoCsvPath());
                return;
            }
            try (InputStream is = resource.getInputStream()) {
                StockImportResultDto imported = stockDataService.importFromStream(
                        is,
                        props.getDemoSymbol(),
                        props.getDemoCompanyName(),
                        true,
                        "SYNTHETIC_DEMO"
                );
                Long stockId = imported.stock().id();
                log.info("Seeded clearly-labelled synthetic demo dataset '{}' with {} records.",
                        props.getDemoSymbol(), imported.totalParsedRows());

                // Train initial Weka J48 Decision Tree on the synthetic demo stock
                decisionTreeService.trainAndEvaluate(stockId, new TrainModelRequest(
                        props.getDefaultShortSma(),
                        props.getDefaultLongSma(),
                        props.getDefaultReturnThresholdPercent(),
                        props.getDefaultTrainRatio(),
                        0.25,
                        3
                ));

                // Generate and persist initial combined trading signals
                signalService.generateSignals(stockId, props.getDefaultShortSma(), props.getDefaultLongSma(), null, null, true);

                // Run an initial out-of-sample backtest so equity curve chart works immediately
                backtestService.runBacktest(new SimulationRequest(
                        stockId, null, null,
                        props.getDefaultShortSma(),
                        props.getDefaultLongSma(),
                        props.getDefaultInitialCash(),
                        props.getDefaultFeePercent(),
                        props.getDefaultSlippagePercent(),
                        new BigDecimal("100.00"),
                        StrategyType.SMA_AND_DECISION_TREE,
                        props.getDefaultReturnThresholdPercent(),
                        props.getDefaultTrainRatio()
                ));
                log.info("Initial J48 model, signals, and out-of-sample demo backtest created.");
            }
        } catch (Exception ex) {
            log.error("Failed to seed synthetic demo data: {}", ex.getMessage(), ex);
        }
    }
}
