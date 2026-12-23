package com.tradingsimulator.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "trading_signals",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_signal_stock_date_sma",
        columnNames = {"stock_id", "signal_date", "short_sma_period", "long_sma_period"}
    ),
    indexes = @Index(name = "idx_signal_stock_date", columnList = "stock_id, signal_date")
)
public class TradingSignal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_id", nullable = false, foreignKey = @ForeignKey(name = "fk_signal_stock"))
    private StockInstrument stock;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "model_id", foreignKey = @ForeignKey(name = "fk_signal_model"))
    private TradingModel model;

    @Column(name = "signal_date", nullable = false)
    private LocalDate signalDate;

    @Column(name = "analysis_price", nullable = false, precision = 19, scale = 6)
    private BigDecimal analysisPrice;

    @Column(name = "short_sma", precision = 19, scale = 6)
    private BigDecimal shortSma;

    @Column(name = "long_sma", precision = 19, scale = 6)
    private BigDecimal longSma;

    @Column(name = "sma_difference", precision = 19, scale = 6)
    private BigDecimal smaDifference;

    @Enumerated(EnumType.STRING)
    @Column(name = "ma_trend", nullable = false, length = 32)
    private TrendType maTrend;

    @Enumerated(EnumType.STRING)
    @Column(name = "ml_prediction", nullable = false, length = 32)
    private PriceDirection mlPrediction;

    @Column(name = "ml_confidence")
    private Double mlConfidence;

    @Enumerated(EnumType.STRING)
    @Column(name = "final_signal", nullable = false, length = 16)
    private SignalType finalSignal;

    @Column(nullable = false, length = 500)
    private String explanation;

    @Column(name = "short_sma_period", nullable = false)
    private int shortSmaPeriod;

    @Column(name = "long_sma_period", nullable = false)
    private int longSmaPeriod;

    @Column(name = "out_of_sample", nullable = false)
    private boolean outOfSample = false;

    @Column(name = "generated_at", nullable = false)
    private LocalDateTime generatedAt;

    @PrePersist
    void onCreate() {
        if (generatedAt == null) generatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public StockInstrument getStock() { return stock; }
    public void setStock(StockInstrument stock) { this.stock = stock; }

    public TradingModel getModel() { return model; }
    public void setModel(TradingModel model) { this.model = model; }

    public LocalDate getSignalDate() { return signalDate; }
    public void setSignalDate(LocalDate signalDate) { this.signalDate = signalDate; }

    public BigDecimal getAnalysisPrice() { return analysisPrice; }
    public void setAnalysisPrice(BigDecimal analysisPrice) { this.analysisPrice = analysisPrice; }

    public BigDecimal getShortSma() { return shortSma; }
    public void setShortSma(BigDecimal shortSma) { this.shortSma = shortSma; }

    public BigDecimal getLongSma() { return longSma; }
    public void setLongSma(BigDecimal longSma) { this.longSma = longSma; }

    public BigDecimal getSmaDifference() { return smaDifference; }
    public void setSmaDifference(BigDecimal smaDifference) { this.smaDifference = smaDifference; }

    public TrendType getMaTrend() { return maTrend; }
    public void setMaTrend(TrendType maTrend) { this.maTrend = maTrend; }

    public PriceDirection getMlPrediction() { return mlPrediction; }
    public void setMlPrediction(PriceDirection mlPrediction) { this.mlPrediction = mlPrediction; }

    public Double getMlConfidence() { return mlConfidence; }
    public void setMlConfidence(Double mlConfidence) { this.mlConfidence = mlConfidence; }

    public SignalType getFinalSignal() { return finalSignal; }
    public void setFinalSignal(SignalType finalSignal) { this.finalSignal = finalSignal; }

    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }

    public int getShortSmaPeriod() { return shortSmaPeriod; }
    public void setShortSmaPeriod(int shortSmaPeriod) { this.shortSmaPeriod = shortSmaPeriod; }

    public int getLongSmaPeriod() { return longSmaPeriod; }
    public void setLongSmaPeriod(int longSmaPeriod) { this.longSmaPeriod = longSmaPeriod; }

    public boolean isOutOfSample() { return outOfSample; }
    public void setOutOfSample(boolean outOfSample) { this.outOfSample = outOfSample; }

    public LocalDateTime getGeneratedAt() { return generatedAt; }
    public void setGeneratedAt(LocalDateTime generatedAt) { this.generatedAt = generatedAt; }
}
