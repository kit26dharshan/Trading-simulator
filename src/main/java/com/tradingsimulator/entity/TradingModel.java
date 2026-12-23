package com.tradingsimulator.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "trading_models",
    indexes = @Index(name = "idx_model_stock_trained", columnList = "stock_id, trained_at")
)
public class TradingModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_id", nullable = false, foreignKey = @ForeignKey(name = "fk_model_stock"))
    private StockInstrument stock;

    @Column(nullable = false, length = 32)
    private String algorithm = "J48";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ModelStatus status;

    @Column(name = "short_sma_period", nullable = false)
    private int shortSmaPeriod;

    @Column(name = "long_sma_period", nullable = false)
    private int longSmaPeriod;

    @Column(name = "return_threshold_percent", nullable = false)
    private double returnThresholdPercent;

    @Column(name = "train_ratio", nullable = false)
    private double trainRatio;

    @Column(name = "total_usable_count", nullable = false)
    private int totalUsableCount;

    @Column(name = "training_count", nullable = false)
    private int trainingCount;

    @Column(name = "testing_count", nullable = false)
    private int testingCount;

    @Column(name = "train_start_date")
    private LocalDate trainStartDate;

    @Column(name = "train_end_date")
    private LocalDate trainEndDate;

    @Column(name = "test_start_date")
    private LocalDate testStartDate;

    @Column(name = "test_end_date")
    private LocalDate testEndDate;

    @Lob
    @Column(name = "tree_text")
    private String treeText;

    @Column(name = "tree_nodes")
    private Integer treeNodes;

    @Column(name = "tree_leaves")
    private Integer treeLeaves;

    @Column(name = "confidence_factor")
    private double confidenceFactor = 0.25;

    @Column(name = "min_num_obj")
    private int minNumObj = 2;

    @Column(name = "features_used", length = 500)
    private String featuresUsed;

    @Column(length = 1000)
    private String notes;

    @Lob
    @Column(name = "serialized_model")
    private byte[] serializedModel;

    @Column(name = "trained_at", nullable = false)
    private LocalDateTime trainedAt;

    @PrePersist
    void onCreate() {
        if (trainedAt == null) trainedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public StockInstrument getStock() { return stock; }
    public void setStock(StockInstrument stock) { this.stock = stock; }

    public String getAlgorithm() { return algorithm; }
    public void setAlgorithm(String algorithm) { this.algorithm = algorithm; }

    public ModelStatus getStatus() { return status; }
    public void setStatus(ModelStatus status) { this.status = status; }

    public int getShortSmaPeriod() { return shortSmaPeriod; }
    public void setShortSmaPeriod(int shortSmaPeriod) { this.shortSmaPeriod = shortSmaPeriod; }

    public int getLongSmaPeriod() { return longSmaPeriod; }
    public void setLongSmaPeriod(int longSmaPeriod) { this.longSmaPeriod = longSmaPeriod; }

    public double getReturnThresholdPercent() { return returnThresholdPercent; }
    public void setReturnThresholdPercent(double returnThresholdPercent) { this.returnThresholdPercent = returnThresholdPercent; }

    public double getTrainRatio() { return trainRatio; }
    public void setTrainRatio(double trainRatio) { this.trainRatio = trainRatio; }

    public int getTotalUsableCount() { return totalUsableCount; }
    public void setTotalUsableCount(int totalUsableCount) { this.totalUsableCount = totalUsableCount; }

    public int getTrainingCount() { return trainingCount; }
    public void setTrainingCount(int trainingCount) { this.trainingCount = trainingCount; }

    public int getTestingCount() { return testingCount; }
    public void setTestingCount(int testingCount) { this.testingCount = testingCount; }

    public LocalDate getTrainStartDate() { return trainStartDate; }
    public void setTrainStartDate(LocalDate trainStartDate) { this.trainStartDate = trainStartDate; }

    public LocalDate getTrainEndDate() { return trainEndDate; }
    public void setTrainEndDate(LocalDate trainEndDate) { this.trainEndDate = trainEndDate; }

    public LocalDate getTestStartDate() { return testStartDate; }
    public void setTestStartDate(LocalDate testStartDate) { this.testStartDate = testStartDate; }

    public LocalDate getTestEndDate() { return testEndDate; }
    public void setTestEndDate(LocalDate testEndDate) { this.testEndDate = testEndDate; }

    public String getTreeText() { return treeText; }
    public void setTreeText(String treeText) { this.treeText = treeText; }

    public Integer getTreeNodes() { return treeNodes; }
    public void setTreeNodes(Integer treeNodes) { this.treeNodes = treeNodes; }

    public Integer getTreeLeaves() { return treeLeaves; }
    public void setTreeLeaves(Integer treeLeaves) { this.treeLeaves = treeLeaves; }

    public double getConfidenceFactor() { return confidenceFactor; }
    public void setConfidenceFactor(double confidenceFactor) { this.confidenceFactor = confidenceFactor; }

    public int getMinNumObj() { return minNumObj; }
    public void setMinNumObj(int minNumObj) { this.minNumObj = minNumObj; }

    public String getFeaturesUsed() { return featuresUsed; }
    public void setFeaturesUsed(String featuresUsed) { this.featuresUsed = featuresUsed; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public byte[] getSerializedModel() { return serializedModel; }
    public void setSerializedModel(byte[] serializedModel) { this.serializedModel = serializedModel; }

    public LocalDateTime getTrainedAt() { return trainedAt; }
    public void setTrainedAt(LocalDateTime trainedAt) { this.trainedAt = trainedAt; }
}
