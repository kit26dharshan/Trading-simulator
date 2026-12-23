package com.tradingsimulator.ml;

import com.tradingsimulator.config.SimulatorProperties;
import com.tradingsimulator.dto.IndicatorDtos.IndicatorPointDto;
import com.tradingsimulator.entity.StockPrice;
import com.tradingsimulator.indicator.TechnicalIndicatorService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class DecisionTreeSplitTest {

    private final TechnicalIndicatorService indicatorService = new TechnicalIndicatorService(null);
    private final DecisionTreeService dtService = new DecisionTreeService(
            null, indicatorService, null, null, new SimulatorProperties(), null);

    @Test
    void enforcesChronologicalSplitWithBoundaryPurgeGap() {
        List<StockPrice> prices = syntheticPrices(220);
        List<IndicatorPointDto> indicators = indicatorService.computeIndicators(prices, 5, 20);

        DecisionTreeService.SplitDataset split = dtService.buildChronologicalSplit(indicators, 0.30, 0.70);

        assertTrue(split.trainRows().size() >= DecisionTreeService.MIN_TRAIN_RECORDS);
        assertTrue(split.testRows().size() >= DecisionTreeService.MIN_TEST_RECORDS);
        assertEquals(1, split.purgeGapRows(), "Should purge 1 boundary row to prevent label leakage");

        LocalDate lastTrainDate = split.trainRows().get(split.trainRows().size() - 1).date();
        LocalDate firstTestDate = split.testRows().get(0).date();
        assertTrue(lastTrainDate.isBefore(firstTestDate));

        // Verify strictly ascending dates inside both splits
        for (int i = 1; i < split.trainRows().size(); i++) {
            assertTrue(split.trainRows().get(i).date().isAfter(split.trainRows().get(i - 1).date()));
        }
        for (int i = 1; i < split.testRows().size(); i++) {
            assertTrue(split.testRows().get(i).date().isAfter(split.testRows().get(i - 1).date()));
        }

        // Verify every train row's NEXT bar date is strictly earlier than firstTestDate
        int lastTrainIdx = split.allUsableRows().indexOf(split.trainRows().get(split.trainRows().size() - 1));
        LocalDate lastTrainTargetDate = split.allUsableRows().get(lastTrainIdx + 1).date();
        assertTrue(lastTrainTargetDate.isBefore(firstTestDate),
                "Last training row label must not reference any date inside the test period");
    }

    @Test
    void handlesInsufficientHistoryGracefully() {
        List<StockPrice> prices = syntheticPrices(30);
        List<IndicatorPointDto> indicators = indicatorService.computeIndicators(prices, 5, 20);
        DecisionTreeService.SplitDataset split = dtService.buildChronologicalSplit(indicators, 0.30, 0.70);
        assertTrue(split.trainRows().isEmpty());
        assertTrue(split.testRows().isEmpty());
    }

    private List<StockPrice> syntheticPrices(int count) {
        Random rng = new Random(7);
        List<StockPrice> list = new ArrayList<>();
        double p = 500.0;
        LocalDate d = LocalDate.of(2024, 1, 1);
        for (int i = 0; i < count; i++) {
            double ret = 0.004 * Math.sin(i / 6.0) + (rng.nextDouble() - 0.5) * 0.025;
            p = Math.max(20.0, p * (1.0 + ret));
            StockPrice sp = new StockPrice();
            sp.setPriceDate(d.plusDays(i));
            BigDecimal bd = BigDecimal.valueOf(Math.round(p * 100.0) / 100.0);
            sp.setOpenPrice(bd);
            sp.setHighPrice(bd);
            sp.setLowPrice(bd);
            sp.setClosePrice(bd);
            sp.setAdjClosePrice(bd);
            sp.setAnalysisPrice(bd);
            sp.setVolume(1_000_000L + rng.nextInt(500_000));
            list.add(sp);
        }
        return list;
    }
}
