package com.tradingsimulator.controller;

import com.tradingsimulator.dto.IndicatorDtos.SignalDto;
import com.tradingsimulator.dto.IndicatorDtos.SignalSeriesDto;
import com.tradingsimulator.signal.SignalGenerationService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/signals")
public class SignalController {

    private final SignalGenerationService signalService;

    public SignalController(SignalGenerationService signalService) {
        this.signalService = signalService;
    }

    @GetMapping("/{stockId}")
    public SignalSeriesDto getSignals(
            @PathVariable Long stockId,
            @RequestParam(defaultValue = "5") int shortPeriod,
            @RequestParam(defaultValue = "20") int longPeriod,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "true") boolean persist) {
        return signalService.generateSignals(stockId, shortPeriod, longPeriod, startDate, endDate, persist);
    }

    @PostMapping("/{stockId}/refresh")
    public SignalSeriesDto refreshSignals(
            @PathVariable Long stockId,
            @RequestParam(defaultValue = "5") int shortPeriod,
            @RequestParam(defaultValue = "20") int longPeriod) {
        return signalService.generateSignals(stockId, shortPeriod, longPeriod, null, null, true);
    }

    @GetMapping("/{stockId}/latest")
    public ResponseEntity<?> getLatestSignal(
            @PathVariable Long stockId,
            @RequestParam(defaultValue = "5") int shortPeriod,
            @RequestParam(defaultValue = "20") int longPeriod) {
        SignalDto latest = signalService.getLatestSignal(stockId, shortPeriod, longPeriod);
        if (latest == null) {
            return ResponseEntity.ok(Map.of("available", false, "message", "No price data available to generate a signal."));
        }
        return ResponseEntity.ok(latest);
    }
}
