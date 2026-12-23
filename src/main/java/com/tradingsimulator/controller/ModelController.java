package com.tradingsimulator.controller;

import com.tradingsimulator.dto.MlDtos.ModelEvaluationDto;
import com.tradingsimulator.dto.MlDtos.ModelPredictionsDto;
import com.tradingsimulator.dto.MlDtos.ModelStatusDto;
import com.tradingsimulator.dto.MlDtos.TrainModelRequest;
import com.tradingsimulator.ml.DecisionTreeService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/models")
public class ModelController {

    private final DecisionTreeService decisionTreeService;

    public ModelController(DecisionTreeService decisionTreeService) {
        this.decisionTreeService = decisionTreeService;
    }

    @PostMapping("/train/{stockId}")
    public ModelStatusDto trainModel(
            @PathVariable Long stockId,
            @RequestBody(required = false) TrainModelRequest request) {
        return decisionTreeService.trainAndEvaluate(stockId, request);
    }

    @GetMapping("/{stockId}/status")
    public ResponseEntity<?> getStatus(@PathVariable Long stockId) {
        ModelStatusDto status = decisionTreeService.getLatestModelStatus(stockId);
        if (status == null) {
            return ResponseEntity.ok(Map.of(
                    "trained", false,
                    "stockId", stockId,
                    "status", "NOT_TRAINED",
                    "message", "No Decision Tree model has been trained yet for this stock."
            ));
        }
        return ResponseEntity.ok(status);
    }

    @GetMapping("/{stockId}/evaluation")
    public ModelEvaluationDto getEvaluation(@PathVariable Long stockId) {
        return decisionTreeService.getLatestEvaluation(stockId);
    }

    @GetMapping("/{stockId}/predictions")
    public ModelPredictionsDto getPredictions(@PathVariable Long stockId) {
        return decisionTreeService.getLatestPredictions(stockId);
    }
}
