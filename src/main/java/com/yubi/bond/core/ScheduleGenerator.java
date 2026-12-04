package com.yubi.bond.core;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;


public final class ScheduleGenerator {
    private static final int SCALE = 10;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private ScheduleGenerator() {}

    public static List<Period> generate(BondTerms t) {
        int step = 12 / t.frequency();
        boolean eom = isEndOfMonth(t.maturityDate());

        List<LocalDate> ends = new ArrayList<>();
        LocalDate nominalStart;
        for (int k = 0; ; k++) {
            LocalDate d = shift(t.maturityDate(), (long) k * step, eom);
            if (d.isAfter(t.issueDate())) ends.add(d);
            else { nominalStart = d; break; }
        }
        Collections.reverse(ends);

        List<Period> out = new ArrayList<>(ends.size());
        for (int i = 0; i < ends.size(); i++) {
            LocalDate accStart = i == 0 ? t.issueDate() : ends.get(i - 1);
            LocalDate nomStart = i == 0 ? nominalStart : ends.get(i - 1);
            LocalDate end = ends.get(i);

            BigDecimal yf = t.dayCount().yearFraction(accStart, end, nomStart, end, t.frequency());
            BigDecimal ratePart = t.couponRate().multiply(yf, DayCount.MC);
            BigDecimal amount = t.faceValue().multiply(ratePart, DayCount.MC).setScale(SCALE, RoundingMode.HALF_EVEN);
            BigDecimal per100 = HUNDRED.multiply(ratePart, DayCount.MC).setScale(SCALE, RoundingMode.HALF_EVEN);
            BigDecimal principal = i == ends.size() - 1 ? t.faceValue() : BigDecimal.ZERO;

            out.add(new Period(accStart, end, nomStart,
                    t.businessDayConvention().adjust(end, t.holidays()),
                    amount, per100, principal));
        }
        return List.copyOf(out);
    }

    private static boolean isEndOfMonth(LocalDate d) {
        return d.getDayOfMonth() == d.lengthOfMonth();
    }

    private static LocalDate shift(LocalDate maturity, long monthsBack, boolean eom) {
        LocalDate m = maturity.minusMonths(monthsBack);
        return eom ? m.withDayOfMonth(m.lengthOfMonth()) : m;
    }
}
