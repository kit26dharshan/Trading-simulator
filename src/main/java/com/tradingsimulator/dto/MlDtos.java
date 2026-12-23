package com.tradingsimulator.dto;

import com.tradingsimulator.entity.ModelStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class MlDtos {
    private MlDtos() {}

    public record TrainModelRequest(
            Integer shortSmaPeriod,
            Integer longSmaPeriod,
            Double returnThresholdPercent,
            Double trainRatio,
            Double confidenceFactor,
            Integer minNumObj
    ) {}

    public record ModelStatusDto(
            Long id,
            Long stockId,
            String symbol,
            String algorithm,
            ModelStatus status,
            int shortSmaPeriod,
            int longSmaPeriod,
            double returnThresholdPercent,
            double trainRatio,
            int totalUsableCount,
            int trainingCount,
            int testingCount,
            LocalDate trainStartDate,
            LocalDate trainEndDate,
            LocalDate testStartDate,
            LocalDate testEndDate,
            String treeText,
            Integer treeNodes,
            Integer treeLeaves,
            double confidenceFactor,
            int minNumObj,
            String featuresUsed,
            String notes,
            LocalDateTime trainedAt,
            Double accuracy
    ) {}

    public record PredictionRowDto(
            LocalDate date,
            double closePrice,
            double nextReturnPercent,
            String actualDirection,
            String predictedDirection,
            double confidence,
            boolean correct
    ) {}

    public record ModelEvaluationDto(
            Long modelId,
            Long stockId,
            String symbol,
            ModelStatus status,
            double accuracy,
            double accuracyPercent,
            double precisionWeighted,
            double recallWeighted,
            double f1Weighted,
            int correctlyClassified,
            int incorrectlyClassified,
            int totalEvaluated,
            List<String> classLabels,
            int[][] confusionMatrix,
            String evaluationSummary,
            LocalDateTime evaluatedAt
    ) {}

    public record ModelPredictionsDto(
            Long modelId,
            Long stockId,
            String symbol,
            ModelStatus status,
            LocalDate testStartDate,
            LocalDate testEndDate,
            List<PredictionRowDto> predictions
    ) {}
}
