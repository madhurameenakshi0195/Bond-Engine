package com.yubi.bond.core;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;


public enum DayCount {
    THIRTY_360,
    THIRTY_E_360,
    ACT_360,
    ACT_365F,
    ACT_ACT_ICMA;

    static final MathContext MC = MathContext.DECIMAL128;

    public long days(LocalDate start, LocalDate end) {
        return switch (this) {
            case THIRTY_360 -> days360(start, end, false);
            case THIRTY_E_360 -> days360(start, end, true);
            default -> ChronoUnit.DAYS.between(start, end);
        };
    }

    public BigDecimal yearFraction(LocalDate start, LocalDate end,
                                   LocalDate refStart, LocalDate refEnd, int frequency) {
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("end date precedes start date");
        }
        long d = days(start, end);
        return switch (this) {
            case THIRTY_360, THIRTY_E_360, ACT_360 -> frac(d, 360);
            case ACT_365F -> frac(d, 365);
            case ACT_ACT_ICMA -> {
                if (refStart == null || refEnd == null) {
                    throw new IllegalArgumentException("ACT/ACT ICMA needs a reference period");
                }
                long ref = ChronoUnit.DAYS.between(refStart, refEnd);
                yield frac(d, ref * frequency);
            }
        };
    }

    private static BigDecimal frac(long num, long den) {
        return BigDecimal.valueOf(num).divide(BigDecimal.valueOf(den), MC);
    }

    private static long days360(LocalDate s, LocalDate e, boolean european) {
        int d1 = s.getDayOfMonth();
        int d2 = e.getDayOfMonth();
        if (european) {
            d1 = Math.min(d1, 30);
            d2 = Math.min(d2, 30);
        } else {
            d1 = Math.min(d1, 30);
            if (d1 == 30) d2 = Math.min(d2, 30);
        }
        return 360L * (e.getYear() - s.getYear())
                + 30L * (e.getMonthValue() - s.getMonthValue())
                + (d2 - d1);
    }
}
