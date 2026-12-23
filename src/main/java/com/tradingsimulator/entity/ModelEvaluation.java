package com.tradingsimulator.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "model_evaluations")
public class ModelEvaluation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "model_id", nullable = false, unique = true, foreignKey = @ForeignKey(name = "fk_eval_model"))
    private TradingModel model;

    @Column(nullable = false)
    private double accuracy;

    @Column(name = "precision_weighted")
    private double precisionWeighted;

    @Column(name = "recall_weighted")
    private double recallWeighted;

    @Column(name = "f1_weighted")
    private double f1Weighted;

    @Column(name = "correctly_classified", nullable = false)
    private int correctlyClassified;

    @Column(name = "incorrectly_classified", nullable = false)
    private int incorrectlyClassified;

    @Column(name = "total_evaluated", nullable = false)
    private int totalEvaluated;

    @Lob
    @Column(name = "confusion_matrix_json")
    private String confusionMatrixJson;

    @Column(name = "class_labels_json", length = 200)
    private String classLabelsJson;

    @Lob
    @Column(name = "predictions_json")
    private String predictionsJson;

    @Lob
    @Column(name = "evaluation_summary")
    private String evaluationSummary;

    @Column(name = "evaluated_at", nullable = false)
    private LocalDateTime evaluatedAt;

    @PrePersist
    void onCreate() {
        if (evaluatedAt == null) evaluatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public TradingModel getModel() { return model; }
    public void setModel(TradingModel model) { this.model = model; }

    public double getAccuracy() { return accuracy; }
    public void setAccuracy(double accuracy) { this.accuracy = accuracy; }

    public double getPrecisionWeighted() { return precisionWeighted; }
    public void setPrecisionWeighted(double precisionWeighted) { this.precisionWeighted = precisionWeighted; }

    public double getRecallWeighted() { return recallWeighted; }
    public void setRecallWeighted(double recallWeighted) { this.recallWeighted = recallWeighted; }

    public double getF1Weighted() { return f1Weighted; }
    public void setF1Weighted(double f1Weighted) { this.f1Weighted = f1Weighted; }

    public int getCorrectlyClassified() { return correctlyClassified; }
    public void setCorrectlyClassified(int correctlyClassified) { this.correctlyClassified = correctlyClassified; }

    public int getIncorrectlyClassified() { return incorrectlyClassified; }
    public void setIncorrectlyClassified(int incorrectlyClassified) { this.incorrectlyClassified = incorrectlyClassified; }

    public int getTotalEvaluated() { return totalEvaluated; }
    public void setTotalEvaluated(int totalEvaluated) { this.totalEvaluated = totalEvaluated; }

    public String getConfusionMatrixJson() { return confusionMatrixJson; }
    public void setConfusionMatrixJson(String confusionMatrixJson) { this.confusionMatrixJson = confusionMatrixJson; }

    public String getClassLabelsJson() { return classLabelsJson; }
    public void setClassLabelsJson(String classLabelsJson) { this.classLabelsJson = classLabelsJson; }

    public String getPredictionsJson() { return predictionsJson; }
    public void setPredictionsJson(String predictionsJson) { this.predictionsJson = predictionsJson; }

    public String getEvaluationSummary() { return evaluationSummary; }
    public void setEvaluationSummary(String evaluationSummary) { this.evaluationSummary = evaluationSummary; }

    public LocalDateTime getEvaluatedAt() { return evaluatedAt; }
    public void setEvaluatedAt(LocalDateTime evaluatedAt) { this.evaluatedAt = evaluatedAt; }
}
