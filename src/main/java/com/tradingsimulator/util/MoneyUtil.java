package com.tradingsimulator.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class MoneyUtil {

    private MoneyUtil() {}

    public static BigDecimal money(BigDecimal value) {
        if (value == null) return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal money4(BigDecimal value) {
        if (value == null) return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        return value.setScale(4, RoundingMode.HALF_UP);
    }

    public static BigDecimal price(BigDecimal value) {
        if (value == null) return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        return value.setScale(4, RoundingMode.HALF_UP);
    }

    public static BigDecimal percentOf(BigDecimal amount, BigDecimal percent) {
        if (amount == null || percent == null) return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        return amount.multiply(percent)
                .divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
    }

    public static double round2(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return 0.0;
        return Math.round(value * 100.0) / 100.0;
    }

    public static double round4(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return 0.0;
        return Math.round(value * 10000.0) / 10000.0;
    }
}
