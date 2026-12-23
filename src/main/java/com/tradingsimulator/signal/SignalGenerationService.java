package com.tradingsimulator.signal;

import com.tradingsimulator.dto.IndicatorDtos.IndicatorPointDto;
import com.tradingsimulator.dto.IndicatorDtos.SignalDto;
import com.tradingsimulator.dto.IndicatorDtos.SignalSeriesDto;
import com.tradingsimulator.entity.*;
import com.tradingsimulator.indicator.TechnicalIndicatorService;
import com.tradingsimulator.ml.DecisionTreeService;
import com.tradingsimulator.repository.TradingSignalRepository;
import com.tradingsimulator.stock.StockDataService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

@Service
public class SignalGenerationService {

    private final StockDataService stockDataService;
    private final TechnicalIndicatorService indicatorService;
    private final DecisionTreeService decisionTreeService;
    private final TradingSignalRepository signalRepo;

    public SignalGenerationService(StockDataService stockDataService,
                                   TechnicalIndicatorService indicatorService,
                                   DecisionTreeService decisionTreeService,
                                   TradingSignalRepository signalRepo) {
        this.stockDataService = stockDataService;
        this.indicatorService = indicatorService;
        this.decisionTreeService = decisionTreeService;
        this.signalRepo = signalRepo;
    }

    @Transactional
    public SignalSeriesDto generateSignals(Long stockId,
                                           int shortPeriod,
                                           int longPeriod,
                                           LocalDate startDate,
                                           LocalDate endDate,
                                           boolean persist) {
        indicatorService.validatePeriods(shortPeriod, longPeriod);
        StockInstrument stock = stockDataService.requireStock(stockId);
        List<StockPrice> prices = stockDataService.fetchPriceEntities(stockId, null, null);
        List<IndicatorPointDto> points = indicatorService.computeIndicators(prices, shortPeriod, longPeriod);

        // Use latest trained J48 model if available for this stock
        Optional<TradingModel> modelOpt = decisionTreeService.findLatestTrainedModel(stockId);
        TradingModel model = modelOpt.orElse(null);
        Map<LocalDate, DecisionTreeService.PredictionOutput> preds =
                model != null ? decisionTreeService.predictForSeries(model, points) : Map.of();

        List<TradingSignal> computedEntities = new ArrayList<>(points.size());
        for (IndicatorPointDto p : points) {
            DecisionTreeService.PredictionOutput pred = preds.get(p.date());
            PriceDirection mlDir = pred != null ? pred.direction() : PriceDirection.UNAVAILABLE;
            Double mlConf = pred != null ? pred.confidence() : null;
            boolean outOfSample = model != null && model.getTestStartDate() != null
                    && !p.date().isBefore(model.getTestStartDate());

            SignalEvaluation eval = combineSignal(p.maTrend(), mlDir, shortPeriod, longPeriod, model != null);

            TradingSignal entity = new TradingSignal();
            entity.setStock(stock);
            entity.setModel(model);
            entity.setSignalDate(p.date());
            entity.setAnalysisPrice(p.analysisPrice());
            entity.setShortSma(p.shortSma());
            entity.setLongSma(p.longSma());
            entity.setSmaDifference(p.smaDifference());
            entity.setMaTrend(p.maTrend());
            entity.setMlPrediction(mlDir);
            entity.setMlConfidence(mlConf);
            entity.setFinalSignal(eval.signal());
            entity.setExplanation(eval.explanation());
            entity.setShortSmaPeriod(shortPeriod);
            entity.setLongSmaPeriod(longPeriod);
            entity.setOutOfSample(outOfSample);
            computedEntities.add(entity);
        }

        if (persist && !computedEntities.isEmpty()) {
            signalRepo.deleteByStockIdAndPeriods(stockId, shortPeriod, longPeriod);
            signalRepo.flush();
            computedEntities = signalRepo.saveAll(computedEntities);
        }

        List<SignalDto> filtered = computedEntities.stream()
                .filter(s -> (startDate == null || !s.getSignalDate().isBefore(startDate))
                        && (endDate == null || !s.getSignalDate().isAfter(endDate)))
                .map(this::toDto)
                .toList();

        int buys = 0, sells = 0, holds = 0;
        for (SignalDto s : filtered) {
            if (s.finalSignal() == SignalType.BUY) buys++;
            else if (s.finalSignal() == SignalType.SELL) sells++;
            else holds++;
        }

        SignalDto latest = filtered.isEmpty() ? null : filtered.get(filtered.size() - 1);
        String modelStatus = model != null
                ? "TRAINED (J48 #" + model.getId() + ", test from " + model.getTestStartDate() + ")"
                : "NOT_TRAINED (train J48 Decision Tree to enable combined ML signals)";

        return new SignalSeriesDto(
                stock.getId(),
                stock.getSymbol(),
                shortPeriod,
                longPeriod,
                model != null,
                modelStatus,
                buys,
                sells,
                holds,
                latest,
                filtered
        );
    }

    @Transactional
    public SignalDto getLatestSignal(Long stockId, int shortPeriod, int longPeriod) {
        SignalSeriesDto series = generateSignals(stockId, shortPeriod, longPeriod, null, null, false);
        return series.latestSignal();
    }

    public record SignalEvaluation(SignalType signal, String explanation) {}

    public SignalEvaluation combineSignal(TrendType maTrend,
                                          PriceDirection mlPrediction,
                                          int shortPeriod,
                                          int longPeriod,
                                          boolean modelAvailable) {
        if (maTrend == TrendType.INSUFFICIENT_DATA) {
            return new SignalEvaluation(SignalType.HOLD,
                    "Insufficient historical data to compute SMA(" + shortPeriod + ") and SMA(" + longPeriod + ").");
        }
        if (!modelAvailable || mlPrediction == PriceDirection.UNAVAILABLE) {
            return new SignalEvaluation(SignalType.HOLD,
                    "MA trend is " + maTrend + ", but Decision Tree prediction is unavailable (insufficient history or model not trained).");
        }
        if (maTrend == TrendType.BULLISH && mlPrediction == PriceDirection.UP) {
            return new SignalEvaluation(SignalType.BUY,
                    "Bullish MA trend (SMA" + shortPeriod + " > SMA" + longPeriod + ") confirmed by J48 Decision Tree predicting UP.");
        }
        if (maTrend == TrendType.BEARISH && mlPrediction == PriceDirection.DOWN) {
            return new SignalEvaluation(SignalType.SELL,
                    "Bearish MA trend (SMA" + shortPeriod + " < SMA" + longPeriod + ") confirmed by J48 Decision Tree predicting DOWN.");
        }
        if (mlPrediction == PriceDirection.FLAT) {
            return new SignalEvaluation(SignalType.HOLD,
                    "MA trend is " + maTrend + ", but J48 Decision Tree predicts FLAT (sideways movement).");
        }
        return new SignalEvaluation(SignalType.HOLD,
                "Indicators disagree: MA trend is " + maTrend + " while J48 Decision Tree predicts " + mlPrediction + ".");
    }

    private SignalDto toDto(TradingSignal s) {
        return new SignalDto(
                s.getId(),
                s.getStock().getId(),
                s.getStock().getSymbol(),
                s.getSignalDate(),
                s.getAnalysisPrice(),
                s.getShortSma(),
                s.getLongSma(),
                s.getSmaDifference(),
                s.getMaTrend(),
                s.getMlPrediction(),
                s.getMlConfidence(),
                s.getFinalSignal(),
                s.getExplanation(),
                s.getShortSmaPeriod(),
                s.getLongSmaPeriod(),
                s.isOutOfSample()
        );
    }
}
