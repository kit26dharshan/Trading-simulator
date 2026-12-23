package com.tradingsimulator.indicator;

import com.tradingsimulator.dto.IndicatorDtos.IndicatorPointDto;
import com.tradingsimulator.entity.StockPrice;
import com.tradingsimulator.entity.TrendType;
import com.tradingsimulator.exception.BusinessValidationException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TechnicalIndicatorServiceTest {

    private final TechnicalIndicatorService service = new TechnicalIndicatorService(null);

    @Test
    void calculatesExactSimpleMovingAveragesAndTrends() {
        List<StockPrice> prices = new ArrayList<>();
        // Strictly rising prices: 10, 20, 30, 40, 50, 60
        for (int i = 0; i < 6; i++) {
            prices.add(price(LocalDate.of(2024, 1, 1).plusDays(i), (i + 1) * 10.0));
        }
        List<IndicatorPointDto> pts = service.computeIndicators(prices, 2, 4);

        // First row has insufficient data
        assertNull(pts.get(0).shortSma());
        assertNull(pts.get(0).longSma());
        assertEquals(TrendType.INSUFFICIENT_DATA, pts.get(0).maTrend());

        // Index 1: SMA(2) = (10 + 20) / 2 = 15, SMA(4) still null
        assertEquals(0, new BigDecimal("15.0000").compareTo(pts.get(1).shortSma()));
        assertNull(pts.get(1).longSma());

        // Index 3: SMA(2) = (30+40)/2 = 35, SMA(4) = (10+20+30+40)/4 = 25 -> BULLISH
        assertEquals(0, new BigDecimal("35.0000").compareTo(pts.get(3).shortSma()));
        assertEquals(0, new BigDecimal("25.0000").compareTo(pts.get(3).longSma()));
        assertEquals(0, new BigDecimal("10.0000").compareTo(pts.get(3).smaDifference()));
        assertEquals(TrendType.BULLISH, pts.get(3).maTrend());
    }

    @Test
    void detectsNeutralAndBearishTrends() {
        List<StockPrice> flat = new ArrayList<>();
        for (int i = 0; i < 10; i++) flat.add(price(LocalDate.of(2024, 1, 1).plusDays(i), 100.0));
        assertEquals(TrendType.NEUTRAL, service.computeIndicators(flat, 3, 5).get(9).maTrend());

        List<StockPrice> falling = new ArrayList<>();
        for (int i = 0; i < 10; i++) falling.add(price(LocalDate.of(2024, 1, 1).plusDays(i), 200.0 - i * 10));
        assertEquals(TrendType.BEARISH, service.computeIndicators(falling, 3, 5).get(9).maTrend());
    }

    @Test
    void indicatorsDoNotLeakFuturePrices() {
        List<StockPrice> base = new ArrayList<>();
        List<StockPrice> perturbedFuture = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            double p = 100 + i * 2.0 + Math.sin(i) * 3.0;
            base.add(price(LocalDate.of(2024, 1, 1).plusDays(i), p));
            // Drastically change prices after index 20
            double p2 = i > 20 ? p * 10.0 : p;
            perturbedFuture.add(price(LocalDate.of(2024, 1, 1).plusDays(i), p2));
        }

        List<IndicatorPointDto> a = service.computeIndicators(base, 5, 10);
        List<IndicatorPointDto> b = service.computeIndicators(perturbedFuture, 5, 10);

        for (int i = 0; i <= 20; i++) {
            assertEquals(a.get(i).shortSma(), b.get(i).shortSma());
            assertEquals(a.get(i).longSma(), b.get(i).longSma());
            assertEquals(a.get(i).rsi14(), b.get(i).rsi14());
            assertEquals(a.get(i).momentum5Percent(), b.get(i).momentum5Percent());
            assertEquals(a.get(i).momentum10Percent(), b.get(i).momentum10Percent());
        }
    }

    @Test
    void rejectsInvalidPeriods() {
        assertThrows(BusinessValidationException.class, () -> service.validatePeriods(10, 5));
        assertThrows(BusinessValidationException.class, () -> service.validatePeriods(10, 10));
        assertThrows(BusinessValidationException.class, () -> service.validatePeriods(1, 10));
    }

    private StockPrice price(LocalDate date, double value) {
        StockPrice sp = new StockPrice();
        sp.setPriceDate(date);
        BigDecimal bd = BigDecimal.valueOf(value);
        sp.setOpenPrice(bd);
        sp.setHighPrice(bd);
        sp.setLowPrice(bd);
        sp.setClosePrice(bd);
        sp.setAdjClosePrice(bd);
        sp.setAnalysisPrice(bd);
        sp.setVolume(100_000L);
        return sp;
    }
}
