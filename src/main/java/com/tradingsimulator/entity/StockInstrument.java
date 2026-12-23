package com.tradingsimulator.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "stock_instruments",
    uniqueConstraints = @UniqueConstraint(name = "uk_stock_symbol", columnNames = "symbol")
)
public class StockInstrument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 32)
    private String symbol;

    @Column(name = "company_name", nullable = false, length = 150)
    private String companyName;

    @Column(nullable = false)
    private boolean synthetic = false;

    @Column(name = "source_type", nullable = false, length = 32)
    private String sourceType = "CSV_UPLOAD";

    @Column(name = "price_column_used", nullable = false, length = 32)
    private String priceColumnUsed = "ADJ_CLOSE";

    @Column(name = "record_count", nullable = false)
    private int recordCount = 0;

    @Column(name = "earliest_date")
    private LocalDate earliestDate;

    @Column(name = "latest_date")
    private LocalDate latestDate;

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

    public String getSymbol() { return symbol; }
    public void setSymbol(String symbol) { this.symbol = symbol; }

    public String getCompanyName() { return companyName; }
    public void setCompanyName(String companyName) { this.companyName = companyName; }

    public boolean isSynthetic() { return synthetic; }
    public void setSynthetic(boolean synthetic) { this.synthetic = synthetic; }

    public String getSourceType() { return sourceType; }
    public void setSourceType(String sourceType) { this.sourceType = sourceType; }

    public String getPriceColumnUsed() { return priceColumnUsed; }
    public void setPriceColumnUsed(String priceColumnUsed) { this.priceColumnUsed = priceColumnUsed; }

    public int getRecordCount() { return recordCount; }
    public void setRecordCount(int recordCount) { this.recordCount = recordCount; }

    public LocalDate getEarliestDate() { return earliestDate; }
    public void setEarliestDate(LocalDate earliestDate) { this.earliestDate = earliestDate; }

    public LocalDate getLatestDate() { return latestDate; }
    public void setLatestDate(LocalDate latestDate) { this.latestDate = latestDate; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
