package com.tradingsimulator.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "trades",
    indexes = {
        @Index(name = "idx_trade_portfolio_date", columnList = "portfolio_id, trade_date"),
        @Index(name = "idx_trade_sim_date", columnList = "simulation_run_id, trade_date"),
        @Index(name = "idx_trade_stock_date", columnList = "stock_id, trade_date")
    }
)
public class Trade {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "portfolio_id", foreignKey = @ForeignKey(name = "fk_trade_portfolio"))
    private VirtualPortfolio portfolio;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "simulation_run_id", foreignKey = @ForeignKey(name = "fk_trade_sim_run"))
    private SimulationRun simulationRun;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_id", nullable = false, foreignKey = @ForeignKey(name = "fk_trade_stock"))
    private StockInstrument stock;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TradeSide side;

    @Column(name = "trade_date", nullable = false)
    private LocalDate tradeDate;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "execution_price", nullable = false, precision = 19, scale = 6)
    private BigDecimal executionPrice;

    @Column(name = "gross_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal grossAmount;

    @Column(name = "fee_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal feeAmount;

    @Column(name = "slippage_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal slippageAmount = BigDecimal.ZERO;

    @Column(name = "total_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalAmount;

    @Column(name = "realized_pnl", precision = 19, scale = 4)
    private BigDecimal realizedPnl;

    @Column(name = "trade_return_percent")
    private Double tradeReturnPercent;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TradeSource source = TradeSource.MANUAL;

    @Column(name = "signal_date")
    private LocalDate signalDate;

    @Column(length = 500)
    private String notes;

    @Column(name = "executed_at", nullable = false)
    private LocalDateTime executedAt;

    @PrePersist
    void onCreate() {
        if (executedAt == null) executedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public VirtualPortfolio getPortfolio() { return portfolio; }
    public void setPortfolio(VirtualPortfolio portfolio) { this.portfolio = portfolio; }

    public SimulationRun getSimulationRun() { return simulationRun; }
    public void setSimulationRun(SimulationRun simulationRun) { this.simulationRun = simulationRun; }

    public StockInstrument getStock() { return stock; }
    public void setStock(StockInstrument stock) { this.stock = stock; }

    public TradeSide getSide() { return side; }
    public void setSide(TradeSide side) { this.side = side; }

    public LocalDate getTradeDate() { return tradeDate; }
    public void setTradeDate(LocalDate tradeDate) { this.tradeDate = tradeDate; }

    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }

    public BigDecimal getExecutionPrice() { return executionPrice; }
    public void setExecutionPrice(BigDecimal executionPrice) { this.executionPrice = executionPrice; }

    public BigDecimal getGrossAmount() { return grossAmount; }
    public void setGrossAmount(BigDecimal grossAmount) { this.grossAmount = grossAmount; }

    public BigDecimal getFeeAmount() { return feeAmount; }
    public void setFeeAmount(BigDecimal feeAmount) { this.feeAmount = feeAmount; }

    public BigDecimal getSlippageAmount() { return slippageAmount; }
    public void setSlippageAmount(BigDecimal slippageAmount) { this.slippageAmount = slippageAmount; }

    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }

    public BigDecimal getRealizedPnl() { return realizedPnl; }
    public void setRealizedPnl(BigDecimal realizedPnl) { this.realizedPnl = realizedPnl; }

    public Double getTradeReturnPercent() { return tradeReturnPercent; }
    public void setTradeReturnPercent(Double tradeReturnPercent) { this.tradeReturnPercent = tradeReturnPercent; }

    public TradeSource getSource() { return source; }
    public void setSource(TradeSource source) { this.source = source; }

    public LocalDate getSignalDate() { return signalDate; }
    public void setSignalDate(LocalDate signalDate) { this.signalDate = signalDate; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public LocalDateTime getExecutedAt() { return executedAt; }
    public void setExecutedAt(LocalDateTime executedAt) { this.executedAt = executedAt; }
}
