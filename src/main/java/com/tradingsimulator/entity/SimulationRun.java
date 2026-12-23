package com.tradingsimulator.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "simulation_runs",
    indexes = @Index(name = "idx_sim_stock_created", columnList = "stock_id, created_at")
)
public class SimulationRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_id", nullable = false, foreignKey = @ForeignKey(name = "fk_sim_stock"))
    private StockInstrument stock;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "model_id", foreignKey = @ForeignKey(name = "fk_sim_model"))
    private TradingModel model;

    @Enumerated(EnumType.STRING)
    @Column(name = "strategy_type", nullable = false, length = 40)
    private StrategyType strategyType;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "short_sma_period", nullable = false)
    private int shortSmaPeriod;

    @Column(name = "long_sma_period", nullable = false)
    private int longSmaPeriod;

    @Column(name = "initial_balance", nullable = false, precision = 19, scale = 4)
    private BigDecimal initialBalance;

    @Column(name = "ending_value", nullable = false, precision = 19, scale = 4)
    private BigDecimal endingValue;

    @Column(name = "final_cash", nullable = false, precision = 19, scale = 4)
    private BigDecimal finalCash;

    @Column(name = "final_holdings_qty", nullable = false)
    private int finalHoldingsQty;

    @Column(name = "final_holdings_value", nullable = false, precision = 19, scale = 4)
    private BigDecimal finalHoldingsValue;

    @Column(name = "realized_pnl", nullable = false, precision = 19, scale = 4)
    private BigDecimal realizedPnl;

    @Column(name = "unrealized_pnl", nullable = false, precision = 19, scale = 4)
    private BigDecimal unrealizedPnl;

    @Column(name = "total_pnl", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalPnl;

    @Column(name = "total_return_percent", nullable = false)
    private double totalReturnPercent;

    @Column(name = "buy_and_hold_return_percent")
    private Double buyAndHoldReturnPercent;

    @Column(name = "buy_count", nullable = false)
    private int buyCount;

    @Column(name = "sell_count", nullable = false)
    private int sellCount;

    @Column(name = "completed_trades", nullable = false)
    private int completedTrades;

    @Column(name = "winning_trades", nullable = false)
    private int winningTrades;

    @Column(name = "losing_trades", nullable = false)
    private int losingTrades;

    @Column(name = "win_rate_percent", nullable = false)
    private double winRatePercent;

    @Column(name = "max_drawdown_percent", nullable = false)
    private double maxDrawdownPercent;

    @Column(name = "avg_trade_return_percent", nullable = false)
    private double avgTradeReturnPercent;

    @Column(name = "fee_percent", nullable = false, precision = 10, scale = 4)
    private BigDecimal feePercent;

    @Column(name = "slippage_percent", nullable = false, precision = 10, scale = 4)
    private BigDecimal slippagePercent;

    @Column(name = "allocation_percent", nullable = false, precision = 10, scale = 4)
    private BigDecimal allocationPercent;

    @Column(name = "execution_price_basis", length = 250)
    private String executionPriceBasis;

    @Lob
    @Column(name = "equity_curve_json")
    private String equityCurveJson;

    @Column(length = 1000)
    private String notes;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public StockInstrument getStock() { return stock; }
    public void setStock(StockInstrument stock) { this.stock = stock; }

    public TradingModel getModel() { return model; }
    public void setModel(TradingModel model) { this.model = model; }

    public StrategyType getStrategyType() { return strategyType; }
    public void setStrategyType(StrategyType strategyType) { this.strategyType = strategyType; }

    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }

    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }

    public int getShortSmaPeriod() { return shortSmaPeriod; }
    public void setShortSmaPeriod(int shortSmaPeriod) { this.shortSmaPeriod = shortSmaPeriod; }

    public int getLongSmaPeriod() { return longSmaPeriod; }
    public void setLongSmaPeriod(int longSmaPeriod) { this.longSmaPeriod = longSmaPeriod; }

    public BigDecimal getInitialBalance() { return initialBalance; }
    public void setInitialBalance(BigDecimal initialBalance) { this.initialBalance = initialBalance; }

    public BigDecimal getEndingValue() { return endingValue; }
    public void setEndingValue(BigDecimal endingValue) { this.endingValue = endingValue; }

    public BigDecimal getFinalCash() { return finalCash; }
    public void setFinalCash(BigDecimal finalCash) { this.finalCash = finalCash; }

    public int getFinalHoldingsQty() { return finalHoldingsQty; }
    public void setFinalHoldingsQty(int finalHoldingsQty) { this.finalHoldingsQty = finalHoldingsQty; }

    public BigDecimal getFinalHoldingsValue() { return finalHoldingsValue; }
    public void setFinalHoldingsValue(BigDecimal finalHoldingsValue) { this.finalHoldingsValue = finalHoldingsValue; }

    public BigDecimal getRealizedPnl() { return realizedPnl; }
    public void setRealizedPnl(BigDecimal realizedPnl) { this.realizedPnl = realizedPnl; }

    public BigDecimal getUnrealizedPnl() { return unrealizedPnl; }
    public void setUnrealizedPnl(BigDecimal unrealizedPnl) { this.unrealizedPnl = unrealizedPnl; }

    public BigDecimal getTotalPnl() { return totalPnl; }
    public void setTotalPnl(BigDecimal totalPnl) { this.totalPnl = totalPnl; }

    public double getTotalReturnPercent() { return totalReturnPercent; }
    public void setTotalReturnPercent(double totalReturnPercent) { this.totalReturnPercent = totalReturnPercent; }

    public Double getBuyAndHoldReturnPercent() { return buyAndHoldReturnPercent; }
    public void setBuyAndHoldReturnPercent(Double buyAndHoldReturnPercent) { this.buyAndHoldReturnPercent = buyAndHoldReturnPercent; }

    public int getBuyCount() { return buyCount; }
    public void setBuyCount(int buyCount) { this.buyCount = buyCount; }

    public int getSellCount() { return sellCount; }
    public void setSellCount(int sellCount) { this.sellCount = sellCount; }

    public int getCompletedTrades() { return completedTrades; }
    public void setCompletedTrades(int completedTrades) { this.completedTrades = completedTrades; }

    public int getWinningTrades() { return winningTrades; }
    public void setWinningTrades(int winningTrades) { this.winningTrades = winningTrades; }

    public int getLosingTrades() { return losingTrades; }
    public void setLosingTrades(int losingTrades) { this.losingTrades = losingTrades; }

    public double getWinRatePercent() { return winRatePercent; }
    public void setWinRatePercent(double winRatePercent) { this.winRatePercent = winRatePercent; }

    public double getMaxDrawdownPercent() { return maxDrawdownPercent; }
    public void setMaxDrawdownPercent(double maxDrawdownPercent) { this.maxDrawdownPercent = maxDrawdownPercent; }

    public double getAvgTradeReturnPercent() { return avgTradeReturnPercent; }
    public void setAvgTradeReturnPercent(double avgTradeReturnPercent) { this.avgTradeReturnPercent = avgTradeReturnPercent; }

    public BigDecimal getFeePercent() { return feePercent; }
    public void setFeePercent(BigDecimal feePercent) { this.feePercent = feePercent; }

    public BigDecimal getSlippagePercent() { return slippagePercent; }
    public void setSlippagePercent(BigDecimal slippagePercent) { this.slippagePercent = slippagePercent; }

    public BigDecimal getAllocationPercent() { return allocationPercent; }
    public void setAllocationPercent(BigDecimal allocationPercent) { this.allocationPercent = allocationPercent; }

    public String getExecutionPriceBasis() { return executionPriceBasis; }
    public void setExecutionPriceBasis(String executionPriceBasis) { this.executionPriceBasis = executionPriceBasis; }

    public String getEquityCurveJson() { return equityCurveJson; }
    public void setEquityCurveJson(String equityCurveJson) { this.equityCurveJson = equityCurveJson; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
