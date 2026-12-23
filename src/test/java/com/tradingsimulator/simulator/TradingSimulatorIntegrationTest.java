package com.tradingsimulator.simulator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tradingsimulator.dto.MlDtos.ModelEvaluationDto;
import com.tradingsimulator.dto.MlDtos.ModelStatusDto;
import com.tradingsimulator.dto.MlDtos.TrainModelRequest;
import com.tradingsimulator.dto.StockDtos.StockImportResultDto;
import com.tradingsimulator.dto.TradingDtos.*;
import com.tradingsimulator.entity.ModelStatus;
import com.tradingsimulator.entity.StrategyType;
import com.tradingsimulator.entity.TradeSide;
import com.tradingsimulator.exception.BusinessValidationException;
import com.tradingsimulator.ml.DecisionTreeService;
import com.tradingsimulator.portfolio.PortfolioService;
import com.tradingsimulator.stock.StockDataService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TradingSimulatorIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private StockDataService stockDataService;
    @Autowired private DecisionTreeService decisionTreeService;
    @Autowired private PortfolioService portfolioService;
    @Autowired private BacktestService backtestService;
    @Autowired private ObjectMapper objectMapper;

    private Long demoStockId;

    @BeforeEach
    void setup() throws Exception {
        portfolioService.resetPortfolio(new ResetPortfolioRequest(
                new BigDecimal("100000.00"), new BigDecimal("0.10"), new BigDecimal("0.05")));

        var existing = stockDataService.listStocks("IT-DEMO");
        if (existing.isEmpty()) {
            try (InputStream is = new ClassPathResource("data/sample-stock-prices.csv").getInputStream()) {
                StockImportResultDto imp = stockDataService.importFromStream(
                        is, "IT-DEMO", "Integration Test Synthetic", true, "SYNTHETIC_DEMO");
                demoStockId = imp.stock().id();
            }
        } else {
            demoStockId = existing.get(0).id();
        }
    }

    @Test
    void fullWorkflowImportTrainEvaluateTradeBacktestAndRestEndpoints() throws Exception {
        // 1. Health endpoint
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        // 2. Re-importing same stock prevents duplicates (upsert)
        try (InputStream is = new ClassPathResource("data/sample-stock-prices.csv").getInputStream()) {
            StockImportResultDto reimp = stockDataService.importFromStream(
                    is, "IT-DEMO", "Integration Test Synthetic", true, "SYNTHETIC_DEMO");
            assertEquals(0, reimp.insertedRows());
            assertEquals(420, reimp.updatedRows());
        }

        // 3. Train actual Weka J48 Decision Tree & evaluate out-of-sample
        ModelStatusDto model = decisionTreeService.trainAndEvaluate(
                demoStockId, new TrainModelRequest(5, 20, 0.30, 0.70, 0.25, 3));
        assertEquals(ModelStatus.TRAINED, model.status());
        assertNotNull(model.treeText());
        assertTrue(model.treeText().contains("J48") || model.treeNodes() >= 1);
        assertTrue(model.trainingCount() > 100);
        assertTrue(model.testingCount() > 50);

        ModelEvaluationDto eval = decisionTreeService.getLatestEvaluation(demoStockId);
        assertEquals(model.testingCount(), eval.totalEvaluated());
        assertEquals(3, eval.confusionMatrix().length);
        assertEquals(eval.correctlyClassified() + eval.incorrectlyClassified(), eval.totalEvaluated());

        // 4. Signals REST API
        mockMvc.perform(get("/api/signals/{stockId}", demoStockId)
                        .param("shortPeriod", "5").param("longPeriod", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modelAvailable").value(true))
                .andExpect(jsonPath("$.signals").isArray());

        // 5. Execute virtual BUY and verify exact fee + slippage + cash math
        TradeDto buy = portfolioService.executeBuy(new TradeOrderRequest(
                demoStockId, 10, LocalDate.of(2025, 6, 2),
                new BigDecimal("0.10"), new BigDecimal("0.05"),
                null, false, "Integration BUY"));
        assertEquals(TradeSide.BUY, buy.side());
        assertEquals(10, buy.quantity());
        assertTrue(buy.feeAmount().compareTo(BigDecimal.ZERO) > 0);
        assertTrue(buy.slippageAmount().compareTo(BigDecimal.ZERO) > 0);

        PortfolioDto afterBuy = portfolioService.getPortfolioSnapshot();
        assertEquals(0, new BigDecimal("100000.00").subtract(buy.totalAmount()).compareTo(afterBuy.cashBalance()));

        // 6. Reject buying with insufficient virtual cash
        assertThrows(BusinessValidationException.class, () -> portfolioService.executeBuy(
                new TradeOrderRequest(demoStockId, 100000, null, null, null, null, false, "Too big")));

        // 7. Reject short selling / selling more than owned
        assertThrows(BusinessValidationException.class, () -> portfolioService.executeSell(
                new TradeOrderRequest(demoStockId, 11, null, null, null, null, false, "Short sell")));

        // 8. Execute valid SELL and verify realized P/L computed
        TradeDto sell = portfolioService.executeSell(new TradeOrderRequest(
                demoStockId, 10, LocalDate.of(2025, 7, 15),
                new BigDecimal("0.10"), new BigDecimal("0.05"),
                null, false, "Integration SELL"));
        assertNotNull(sell.realizedPnl());
        PortfolioDto afterSell = portfolioService.getPortfolioSnapshot();
        assertEquals(0, afterSell.holdings().size());
        assertEquals(0, sell.realizedPnl().compareTo(afterSell.realizedPnl()));

        // 9. Prevent duplicate signal-based execution on the same signal date
        portfolioService.executeBuy(new TradeOrderRequest(
                demoStockId, 2, LocalDate.of(2025, 8, 1),
                new BigDecimal("0.10"), new BigDecimal("0.00"),
                LocalDate.of(2025, 8, 1), true, "Signal BUY"));
        assertThrows(BusinessValidationException.class, () -> portfolioService.executeBuy(
                new TradeOrderRequest(demoStockId, 2, LocalDate.of(2025, 8, 1),
                        new BigDecimal("0.10"), new BigDecimal("0.00"),
                        LocalDate.of(2025, 8, 1), true, "Duplicate Signal BUY")));

        // 10. Run out-of-sample backtest & verify isolation from live portfolio
        SimulationRunDto sim = backtestService.runBacktest(new SimulationRequest(
                demoStockId, null, null, 5, 20,
                new BigDecimal("100000.00"), new BigDecimal("0.10"), new BigDecimal("0.05"),
                new BigDecimal("100.00"), StrategyType.SMA_AND_DECISION_TREE, 0.30, 0.70));
        assertNotNull(sim.id());
        assertFalse(sim.equityCurve().isEmpty());
        assertTrue(sim.executionPriceBasis().contains("Open"));
        assertFalse(sim.startDate().isBefore(model.testStartDate()));
        assertTrue(sim.finalCash().compareTo(BigDecimal.ZERO) >= 0);

        // 11. Reports, trade export CSV, and indicators REST endpoints
        mockMvc.perform(get("/api/reports/performance").param("stockId", String.valueOf(demoStockId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTrades").value(3));

        mockMvc.perform(get("/api/trades/export"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"));

        mockMvc.perform(get("/api/stocks/{id}/indicators", demoStockId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sufficientData").value(true));

        // 12. REST validation error returns JSON 400 (no stack trace)
        TradeOrderRequest badOrder = new TradeOrderRequest(demoStockId, 0, null, null, null, null, false, "");
        mockMvc.perform(post("/api/trades/buy")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badOrder)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
