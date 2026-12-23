package com.tradingsimulator.signal;

import com.tradingsimulator.entity.PriceDirection;
import com.tradingsimulator.entity.SignalType;
import com.tradingsimulator.entity.TrendType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SignalGenerationServiceTest {

    private final SignalGenerationService service = new SignalGenerationService(null, null, null, null);

    @Test
    void combinesMovingAverageAndDecisionTreeRulesProperly() {
        assertEquals(SignalType.BUY,
                service.combineSignal(TrendType.BULLISH, PriceDirection.UP, 5, 20, true).signal());
        assertEquals(SignalType.SELL,
                service.combineSignal(TrendType.BEARISH, PriceDirection.DOWN, 5, 20, true).signal());
        assertEquals(SignalType.HOLD,
                service.combineSignal(TrendType.BULLISH, PriceDirection.DOWN, 5, 20, true).signal());
        assertEquals(SignalType.HOLD,
                service.combineSignal(TrendType.BEARISH, PriceDirection.UP, 5, 20, true).signal());
        assertEquals(SignalType.HOLD,
                service.combineSignal(TrendType.BULLISH, PriceDirection.FLAT, 5, 20, true).signal());
        assertEquals(SignalType.HOLD,
                service.combineSignal(TrendType.INSUFFICIENT_DATA, PriceDirection.UP, 5, 20, true).signal());
        assertEquals(SignalType.HOLD,
                service.combineSignal(TrendType.BULLISH, PriceDirection.UNAVAILABLE, 5, 20, false).signal());
    }
}
