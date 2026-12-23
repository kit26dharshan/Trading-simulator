package com.tradingsimulator.dto;

import com.tradingsimulator.entity.PriceDirection;
import com.tradingsimulator.entity.SignalType;
import com.tradingsimulator.entity.TrendType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class IndicatorDtos {
    private IndicatorDtos() {}

    public record IndicatorPointDto(
            LocalDate date,
            BigDecimal open,
            BigDecimal high,
            BigDecimal low,
            BigDecimal close,
            BigDecimal adjClose,
            BigDecimal analysisPrice,
            Long volume,
            BigDecimal shortSma,
            BigDecimal longSma,
            BigDecimal smaDifference,
            TrendType maTrend,
            Double dailyReturnPercent,
            Double momentum5Percent,
            Double momentum10Percent,
            Double rsi14,
            Double volumeRatio
    ) {}

    public record IndicatorSeriesDto(
            Long stockId,
            String symbol,
            int shortSmaPeriod,
            int longSmaPeriod,
            int totalPoints,
            boolean sufficientData,
            String message,
            List<IndicatorPointDto> points
    ) {}

    public record SignalDto(
            Long id,
            Long stockId,
            String symbol,
            LocalDate date,
            BigDecimal analysisPrice,
            BigDecimal shortSma,
            BigDecimal longSma,
            BigDecimal smaDifference,
            TrendType maTrend,
            PriceDirection mlPrediction,
            Double mlConfidence,
            SignalType finalSignal,
            String explanation,
            int shortSmaPeriod,
            int longSmaPeriod,
            boolean outOfSample
    ) {}

    public record SignalSeriesDto(
            Long stockId,
            String symbol,
            int shortSmaPeriod,
            int longSmaPeriod,
            boolean modelAvailable,
            String modelStatus,
            int buyCount,
            int sellCount,
            int holdCount,
            SignalDto latestSignal,
            List<SignalDto> signals
    ) {}
}
