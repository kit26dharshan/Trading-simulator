package com.tradingsimulator.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "virtual_portfolios",
    uniqueConstraints = @UniqueConstraint(name = "uk_portfolio_name", columnNames = "name")
)
public class VirtualPortfolio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64)
    private String name = "DEFAULT";

    @Column(name = "initial_cash", nullable = false, precision = 19, scale = 4)
    private BigDecimal initialCash;

    @Column(name = "cash_balance", nullable = false, precision = 19, scale = 4)
    private BigDecimal cashBalance;

    @Column(name = "realized_pnl", nullable = false, precision = 19, scale = 4)
    private BigDecimal realizedPnl = BigDecimal.ZERO;

    @Column(name = "default_fee_percent", nullable = false, precision = 10, scale = 4)
    private BigDecimal defaultFeePercent = new BigDecimal("0.1000");

    @Column(name = "default_slippage_percent", nullable = false, precision = 10, scale = 4)
    private BigDecimal defaultSlippagePercent = new BigDecimal("0.0500");

    @Column(name = "default_short_sma", nullable = false)
    private int defaultShortSma = 5;

    @Column(name = "default_long_sma", nullable = false)
    private int defaultLongSma = 20;

    @Column(name = "default_return_threshold", nullable = false)
    private double defaultReturnThreshold = 0.30;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public BigDecimal getInitialCash() { return initialCash; }
    public void setInitialCash(BigDecimal initialCash) { this.initialCash = initialCash; }

    public BigDecimal getCashBalance() { return cashBalance; }
    public void setCashBalance(BigDecimal cashBalance) { this.cashBalance = cashBalance; }

    public BigDecimal getRealizedPnl() { return realizedPnl; }
    public void setRealizedPnl(BigDecimal realizedPnl) { this.realizedPnl = realizedPnl; }

    public BigDecimal getDefaultFeePercent() { return defaultFeePercent; }
    public void setDefaultFeePercent(BigDecimal defaultFeePercent) { this.defaultFeePercent = defaultFeePercent; }

    public BigDecimal getDefaultSlippagePercent() { return defaultSlippagePercent; }
    public void setDefaultSlippagePercent(BigDecimal defaultSlippagePercent) { this.defaultSlippagePercent = defaultSlippagePercent; }

    public int getDefaultShortSma() { return defaultShortSma; }
    public void setDefaultShortSma(int defaultShortSma) { this.defaultShortSma = defaultShortSma; }

    public int getDefaultLongSma() { return defaultLongSma; }
    public void setDefaultLongSma(int defaultLongSma) { this.defaultLongSma = defaultLongSma; }

    public double getDefaultReturnThreshold() { return defaultReturnThreshold; }
    public void setDefaultReturnThreshold(double defaultReturnThreshold) { this.defaultReturnThreshold = defaultReturnThreshold; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
