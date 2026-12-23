package com.tradingsimulator.indicator;

import com.tradingsimulator.dto.IndicatorDtos.IndicatorPointDto;
import com.tradingsimulator.dto.IndicatorDtos.IndicatorSeriesDto;
import com.tradingsimulator.entity.StockInstrument;
import com.tradingsimulator.entity.StockPrice;
import com.tradingsimulator.entity.TrendType;
import com.tradingsimulator.exception.BusinessValidationException;
import com.tradingsimulator.stock.StockDataService;
import com.tradingsimulator.util.MoneyUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
public class TechnicalIndicatorService {

    private final StockDataService stockDataService;

    public TechnicalIndicatorService(StockDataService stockDataService) {
        this.stockDataService = stockDataService;
    }

    public void validatePeriods(int shortPeriod, int longPeriod) {
        if (shortPeriod < 2 || shortPeriod > 100) {
            throw new BusinessValidationException("Short SMA period must be between 2 and 100.");
        }
        if (longPeriod < 3 || longPeriod > 250) {
            throw new BusinessValidationException("Long SMA period must be between 3 and 250.");
        }
        if (shortPeriod >= longPeriod) {
            throw new BusinessValidationException("Short SMA period (" + shortPeriod
                    + ") must be strictly less than Long SMA period (" + longPeriod + ").");
        }
    }

    @Transactional(readOnly = true)
    public IndicatorSeriesDto calculateForStock(Long stockId,
                                                int shortPeriod,
                                                int longPeriod,
                                                LocalDate startDate,
                                                LocalDate endDate) {
        validatePeriods(shortPeriod, longPeriod);
        StockInstrument stock = stockDataService.requireStock(stockId);
        // Fetch ALL prices so warm-up window before startDate is computed accurately without data loss
        List<StockPrice> allPrices = stockDataService.fetchPriceEntities(stockId, null, null);
        List<IndicatorPointDto> allPoints = computeIndicators(allPrices, shortPeriod, longPeriod);

        List<IndicatorPointDto> filtered = allPoints.stream()
                .filter(p -> (startDate == null || !p.date().isBefore(startDate))
                        && (endDate == null || !p.date().isAfter(endDate)))
                .toList();

        boolean sufficient = allPrices.size() >= longPeriod;
        String message = sufficient
                ? "Calculated SMA(" + shortPeriod + "), SMA(" + longPeriod + "), RSI(14), Momentum, and Volume Ratio using strictly historical observations up to each date."
                : "Insufficient historical data: found " + allPrices.size() + " record(s), need at least " + longPeriod + " for Long SMA(" + longPeriod + ").";

        return new IndicatorSeriesDto(
                stock.getId(),
                stock.getSymbol(),
                shortPeriod,
                longPeriod,
                filtered.size(),
                sufficient,
                message,
                filtered
        );
    }

    /**
     * Computes indicators strictly causally: for index i, ONLY prices[0..i] are inspected.
     * No future observations are ever accessed.
     */
    public List<IndicatorPointDto> computeIndicators(List<StockPrice> prices, int shortPeriod, int longPeriod) {
        validatePeriods(shortPeriod, longPeriod);
        int n = prices.size();
        List<IndicatorPointDto> result = new ArrayList<>(n);
        if (n == 0) return result;

        double[] closes = new double[n];
        double[] volumes = new double[n];
        boolean[] hasVolume = new boolean[n];

        for (int i = 0; i < n; i++) {
            StockPrice p = prices.get(i);
            closes[i] = p.getAnalysisPrice().doubleValue();
            if (p.getVolume() != null && p.getVolume() > 0) {
                volumes[i] = p.getVolume().doubleValue();
                hasVolume[i] = true;
            }
        }

        // Precompute Wilder's RSI(14) causally using only past deltas
        double[] rsi14 = computeRsi(closes, 14);

        for (int i = 0; i < n; i++) {
            StockPrice p = prices.get(i);

            BigDecimal shortSma = i + 1 >= shortPeriod ? sma(prices, i - shortPeriod + 1, i) : null;
            BigDecimal longSma = i + 1 >= longPeriod ? sma(prices, i - longPeriod + 1, i) : null;
            BigDecimal smaDiff = null;
            TrendType trend;

            if (shortSma != null && longSma != null) {
                smaDiff = shortSma.subtract(longSma).setScale(4, RoundingMode.HALF_UP);
                int cmp = smaDiff.compareTo(BigDecimal.ZERO);
                if (cmp > 0) {
                    trend = TrendType.BULLISH;
                } else if (cmp < 0) {
                    trend = TrendType.BEARISH;
                } else {
                    trend = TrendType.NEUTRAL;
                }
            } else {
                trend = TrendType.INSUFFICIENT_DATA;
            }

            Double dailyRet = (i >= 1 && closes[i - 1] > 0)
                    ? MoneyUtil.round4(((closes[i] - closes[i - 1]) / closes[i - 1]) * 100.0)
                    : null;
            Double mom5 = (i >= 5 && closes[i - 5] > 0)
                    ? MoneyUtil.round4(((closes[i] - closes[i - 5]) / closes[i - 5]) * 100.0)
                    : null;
            Double mom10 = (i >= 10 && closes[i - 10] > 0)
                    ? MoneyUtil.round4(((closes[i] - closes[i - 10]) / closes[i - 10]) * 100.0)
                    : null;
            Double rsi = Double.isNaN(rsi14[i]) ? null : MoneyUtil.round2(rsi14[i]);

            Double volRatio = null;
            if (hasVolume[i] && i + 1 >= 10) {
                double sumVol = 0.0;
                int countVol = 0;
                for (int j = i - 9; j <= i; j++) {
                    if (hasVolume[j]) {
                        sumVol += volumes[j];
                        countVol++;
                    }
                }
                if (countVol >= 5 && sumVol > 0) {
                    double avgVol = sumVol / countVol;
                    volRatio = MoneyUtil.round4(volumes[i] / avgVol);
                }
            }

            result.add(new IndicatorPointDto(
                    p.getPriceDate(),
                    p.getOpenPrice(),
                    p.getHighPrice(),
                    p.getLowPrice(),
                    p.getClosePrice(),
                    p.getAdjClosePrice(),
                    p.getAnalysisPrice(),
                    p.getVolume(),
                    shortSma,
                    longSma,
                    smaDiff,
                    trend,
                    dailyRet,
                    mom5,
                    mom10,
                    rsi,
                    volRatio
            ));
        }

        return result;
    }

    private BigDecimal sma(List<StockPrice> prices, int startIdx, int endIdx) {
        BigDecimal sum = BigDecimal.ZERO;
        int count = endIdx - startIdx + 1;
        for (int i = startIdx; i <= endIdx; i++) {
            sum = sum.add(prices.get(i).getAnalysisPrice());
        }
        return sum.divide(BigDecimal.valueOf(count), 4, RoundingMode.HALF_UP);
    }

    private double[] computeRsi(double[] closes, int period) {
        int n = closes.length;
        double[] rsi = new double[n];
        for (int i = 0; i < n; i++) rsi[i] = Double.NaN;
        if (n <= period) return rsi;

        double gainSum = 0.0;
        double lossSum = 0.0;
        for (int i = 1; i <= period; i++) {
            double change = closes[i] - closes[i - 1];
            if (change > 0) gainSum += change;
            else lossSum -= change;
        }
        double avgGain = gainSum / period;
        double avgLoss = lossSum / period;
        rsi[period] = calcRsiValue(avgGain, avgLoss);

        for (int i = period + 1; i < n; i++) {
            double change = closes[i] - closes[i - 1];
            double gain = Math.max(change, 0.0);
            double loss = Math.max(-change, 0.0);
            avgGain = ((avgGain * (period - 1)) + gain) / period;
            avgLoss = ((avgLoss * (period - 1)) + loss) / period;
            rsi[i] = calcRsiValue(avgGain, avgLoss);
        }
        return rsi;
    }

    private double calcRsiValue(double avgGain, double avgLoss) {
        if (avgLoss == 0.0 && avgGain == 0.0) return 50.0;
        if (avgLoss == 0.0) return 100.0;
        double rs = avgGain / avgLoss;
        return 100.0 - (100.0 / (1.0 + rs));
    }
}
