package com.yubi.bond.core;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class DayCountTest {
    private static LocalDate d(String s) { return LocalDate.parse(s); }

    @Test void thirty360HandlesMonthEnds() {
        assertEquals(29, DayCount.THIRTY_360.days(d("2024-01-31"), d("2024-02-29")));
        assertEquals(180, DayCount.THIRTY_360.days(d("2024-01-15"), d("2024-07-15")));
        // d1 = 31 -> 30, so d2 = 31 -> 30 as well: Jan 31 -> Mar 31 is exactly 60 days
        assertEquals(60, DayCount.THIRTY_360.days(d("2024-01-31"), d("2024-03-31")));
        // d1 = 28 keeps d2 = 31 as 31 under Bond Basis
        assertEquals(63, DayCount.THIRTY_360.days(d("2024-01-28"), d("2024-03-31")));
    }

    @Test void thirtyE360CapsBothDates() {
        assertEquals(62, DayCount.THIRTY_E_360.days(d("2024-01-28"), d("2024-03-31")));
    }

    @Test void actualConventionsUseCalendarDays() {
        assertEquals(2, DayCount.ACT_360.days(d("2024-02-28"), d("2024-03-01")));      // leap year
        assertEquals(1, DayCount.ACT_365F.days(d("2023-02-28"), d("2023-03-01")));
        BigDecimal yf = DayCount.ACT_365F.yearFraction(d("2024-01-01"), d("2025-01-01"), null, null, 2);
        assertEquals(366.0 / 365.0, yf.doubleValue(), 1e-15);                           // 2024 is a leap year
    }

    @Test void actActIcmaIsExactlyOnePeriodFraction() {
        // full semi-annual regular period -> 1/2 year, regardless of its length in days
        BigDecimal yf = DayCount.ACT_ACT_ICMA.yearFraction(d("2024-01-15"), d("2024-07-15"),
                d("2024-01-15"), d("2024-07-15"), 2);
        assertEquals(0, yf.compareTo(new BigDecimal("0.5")));
        assertThrows(IllegalArgumentException.class,
                () -> DayCount.ACT_ACT_ICMA.yearFraction(d("2024-01-15"), d("2024-07-15"), null, null, 2));
    }

    @Test void endBeforeStartIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> DayCount.ACT_360.yearFraction(d("2024-02-01"), d("2024-01-01"), null, null, 2));
    }
}
