package com.tradingsimulator.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(
    name = "stock_prices",
    uniqueConstraints = @UniqueConstraint(name = "uk_stock_price_date", columnNames = {"stock_id", "price_date"}),
    indexes = @Index(name = "idx_stock_price_stock_date", columnList = "stock_id, price_date")
)
public class StockPrice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_id", nullable = false, foreignKey = @ForeignKey(name = "fk_price_stock"))
    private StockInstrument stock;

    @Column(name = "price_date", nullable = false)
    private LocalDate priceDate;

    @Column(name = "open_price", precision = 19, scale = 6)
    private BigDecimal openPrice;

    @Column(name = "high_price", precision = 19, scale = 6)
    private BigDecimal highPrice;

    @Column(name = "low_price", precision = 19, scale = 6)
    private BigDecimal lowPrice;

    @Column(name = "close_price", nullable = false, precision = 19, scale = 6)
    private BigDecimal closePrice;

    @Column(name = "adj_close_price", precision = 19, scale = 6)
    private BigDecimal adjClosePrice;

    @Column(name = "analysis_price", nullable = false, precision = 19, scale = 6)
    private BigDecimal analysisPrice;

    @Column(name = "volume")
    private Long volume;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public StockInstrument getStock() { return stock; }
    public void setStock(StockInstrument stock) { this.stock = stock; }

    public LocalDate getPriceDate() { return priceDate; }
    public void setPriceDate(LocalDate priceDate) { this.priceDate = priceDate; }

    public BigDecimal getOpenPrice() { return openPrice; }
    public void setOpenPrice(BigDecimal openPrice) { this.openPrice = openPrice; }

    public BigDecimal getHighPrice() { return highPrice; }
    public void setHighPrice(BigDecimal highPrice) { this.highPrice = highPrice; }

    public BigDecimal getLowPrice() { return lowPrice; }
    public void setLowPrice(BigDecimal lowPrice) { this.lowPrice = lowPrice; }

    public BigDecimal getClosePrice() { return closePrice; }
    public void setClosePrice(BigDecimal closePrice) { this.closePrice = closePrice; }

    public BigDecimal getAdjClosePrice() { return adjClosePrice; }
    public void setAdjClosePrice(BigDecimal adjClosePrice) { this.adjClosePrice = adjClosePrice; }

    public BigDecimal getAnalysisPrice() { return analysisPrice; }
    public void setAnalysisPrice(BigDecimal analysisPrice) { this.analysisPrice = analysisPrice; }

    public Long getVolume() { return volume; }
    public void setVolume(Long volume) { this.volume = volume; }
}
