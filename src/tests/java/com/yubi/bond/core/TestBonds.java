package com.yubi.bond.core;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Random;
import java.util.Set;

final class TestBonds {
    private TestBonds() {}

    static BondTerms bond(String coupon, int freq, String issue, String maturity, DayCount dc) {
        return new BondTerms(BigDecimal.valueOf(100), new BigDecimal(coupon), freq,
                LocalDate.parse(issue), LocalDate.parse(maturity), dc, BusinessDayConvention.NONE, Set.of());
    }

    static final int[] FREQS = {1, 2, 4, 12};

    /** Random but reproducible bond + settlement date. */
    static BondTerms randomBond(Random r) {
        LocalDate issue = LocalDate.of(2015, 1, 1).plusDays(r.nextInt(3650));
        LocalDate maturity = issue.plusMonths(12L * (1 + r.nextInt(30)) + r.nextInt(12)).plusDays(r.nextInt(28));
        double coupon = r.nextInt(5) == 0 ? 0.0 : r.nextInt(1200) / 10000.0;
        return new BondTerms(BigDecimal.valueOf(100 * (1 + r.nextInt(10))), BigDecimal.valueOf(coupon),
                FREQS[r.nextInt(FREQS.length)], issue, maturity,
                DayCount.values()[r.nextInt(DayCount.values().length)],
                BusinessDayConvention.values()[r.nextInt(BusinessDayConvention.values().length)], Set.of());
    }

    static LocalDate randomSettle(BondTerms t, Random r) {
        long span = java.time.temporal.ChronoUnit.DAYS.between(t.issueDate(), t.maturityDate());
        return t.issueDate().plusDays((long) (r.nextDouble() * (span - 1)));
    }
}
