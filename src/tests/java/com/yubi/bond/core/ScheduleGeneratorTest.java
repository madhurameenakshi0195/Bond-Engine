package com.yubi.bond.core;

import static com.yubi.bond.core.TestBonds.bond;
import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ScheduleGeneratorTest {
    private static LocalDate d(String s) { return LocalDate.parse(s); }

    @Test void regularSemiAnnualSchedule() {
        List<Period> s = ScheduleGenerator.generate(bond("0.06", 2, "2020-01-15", "2025-01-15", DayCount.THIRTY_360));
        assertEquals(10, s.size());
        assertEquals(d("2020-01-15"), s.get(0).accrualStart());
        assertEquals(d("2020-07-15"), s.get(0).accrualEnd());
        assertEquals(0, s.get(0).couponAmount().compareTo(new BigDecimal("3")));
        assertEquals(d("2025-01-15"), s.get(9).accrualEnd());
    }

    @Test void principalRepaidExactlyOnceAtMaturity() {
        List<Period> s = ScheduleGenerator.generate(bond("0.05", 4, "2021-03-10", "2031-03-10", DayCount.ACT_365F));
        BigDecimal sum = s.stream().map(Period::principal).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, sum.compareTo(new BigDecimal("100")));
        assertEquals(0, s.get(s.size() - 1).principal().compareTo(new BigDecimal("100")));
    }

    @Test void datesStrictlyIncreaseAndAreContiguous() {
        List<Period> s = ScheduleGenerator.generate(bond("0.07", 12, "2022-05-20", "2027-02-11", DayCount.ACT_360));
        for (int i = 1; i < s.size(); i++) {
            assertTrue(s.get(i).accrualEnd().isAfter(s.get(i - 1).accrualEnd()));
            assertEquals(s.get(i - 1).accrualEnd(), s.get(i).accrualStart());
        }
    }

    @Test void endOfMonthRuleKeepsMonthEnds() {
        List<Period> s = ScheduleGenerator.generate(bond("0.06", 2, "2026-01-01", "2028-02-29", DayCount.THIRTY_360));
        List<LocalDate> ends = s.stream().map(Period::accrualEnd).toList();
        assertTrue(ends.contains(d("2027-08-31")));
        assertTrue(ends.contains(d("2027-02-28")));
        assertTrue(ends.contains(d("2026-08-31")));
    }

    @Test void shortFirstCouponIsProrated() {
        List<Period> s = ScheduleGenerator.generate(bond("0.06", 2, "2020-03-01", "2025-01-15", DayCount.THIRTY_360));
        assertEquals(10, s.size());
        assertEquals(d("2020-03-01"), s.get(0).accrualStart());
        assertEquals(d("2020-01-15"), s.get(0).nominalStart());
        BigDecimal first = s.get(0).couponPer100();
        assertTrue(first.compareTo(BigDecimal.ZERO) > 0 && first.compareTo(new BigDecimal("3")) < 0);
    }

    @Test void businessDayAdjustment() {
        // 2024-06-15 is a Saturday
        assertEquals(d("2024-06-17"), BusinessDayConvention.FOLLOWING.adjust(d("2024-06-15"), Set.of()));
        // 2024-06-30 is a Sunday; following would cross into July, modified following goes back to Friday
        assertEquals(d("2024-07-01"), BusinessDayConvention.FOLLOWING.adjust(d("2024-06-30"), Set.of()));
        assertEquals(d("2024-06-28"), BusinessDayConvention.MODIFIED_FOLLOWING.adjust(d("2024-06-30"), Set.of()));
        // explicit holiday on a weekday
        assertEquals(d("2024-06-11"), BusinessDayConvention.FOLLOWING.adjust(d("2024-06-10"), Set.of(d("2024-06-10"))));
        assertEquals(d("2024-06-15"), BusinessDayConvention.NONE.adjust(d("2024-06-15"), Set.of()));
    }

    @Test void invalidTermSheetsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> bond("0.06", 5, "2020-01-01", "2025-01-01", DayCount.ACT_360));
        assertThrows(IllegalArgumentException.class, () -> bond("0.06", 2, "2025-01-01", "2020-01-01", DayCount.ACT_360));
        assertThrows(IllegalArgumentException.class, () -> bond("1.5", 2, "2020-01-01", "2025-01-01", DayCount.ACT_360));
        assertThrows(IllegalArgumentException.class, () -> bond("-0.01", 2, "2020-01-01", "2025-01-01", DayCount.ACT_360));
    }
}
