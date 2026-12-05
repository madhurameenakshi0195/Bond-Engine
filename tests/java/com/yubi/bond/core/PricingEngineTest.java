package com.yubi.bond.core;

import static com.yubi.bond.core.TestBonds.*;
import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Random;
import org.junit.jupiter.api.Test;

class PricingEngineTest {
    private final PricingEngine engine = new PricingEngine();
    private static LocalDate d(String s) { return LocalDate.parse(s); }

    // ---- known values -------------------------------------------------------------

    @Test void couponEqualsYieldPricesAtParOnCouponDate() {
        BondTerms t = bond("0.06", 2, "2020-01-15", "2025-01-15", DayCount.THIRTY_360);
        PricingResult r = engine.priceFromYield(t, d("2022-07-15"), 0.06);
        assertEquals(100.0, r.cleanPrice().doubleValue(), 1e-8);
        assertEquals(0.0, r.accruedInterest().doubleValue(), 1e-12);
    }

    @Test void zeroCouponMatchesClosedForm() {
        BondTerms t = bond("0", 2, "2024-01-01", "2026-01-01", DayCount.THIRTY_360);
        PricingResult r = engine.priceFromYield(t, d("2024-01-01"), 0.05);
        assertEquals(100.0 / Math.pow(1.025, 4), r.dirtyPrice().doubleValue(), 1e-7);
    }

    @Test void accruedInterestMidPeriod() {
        BondTerms t = bond("0.06", 2, "2020-01-15", "2025-01-15", DayCount.THIRTY_360);
        PricingResult r = engine.priceFromYield(t, d("2020-03-15"), 0.06);   // 60 of 180 days
        assertEquals(1.0, r.accruedInterest().doubleValue(), 1e-8);
        assertEquals(d("2020-07-15"), r.nextCouponDate());
    }

    @Test void premiumAndDiscountOrdering() {
        BondTerms t = bond("0.08", 2, "2020-01-15", "2030-01-15", DayCount.THIRTY_360);
        LocalDate s = d("2023-01-15");
        assertTrue(engine.priceFromYield(t, s, 0.06).cleanPrice().doubleValue() > 100.0);
        assertTrue(engine.priceFromYield(t, s, 0.10).cleanPrice().doubleValue() < 100.0);
    }

    // ---- invariants ---------------------------------------------------------------

    @Test void dirtyEqualsCleanPlusAccruedExactly() {
        Random r = new Random(11);
        for (int i = 0; i < 300; i++) {
            BondTerms t = randomBond(r);
            PricingResult p = engine.priceFromYield(t, randomSettle(t, r), 0.01 + r.nextDouble() * 0.15);
            assertEquals(0, p.cleanPrice().add(p.accruedInterest()).compareTo(p.dirtyPrice()));
        }
    }

    @Test void yieldPriceRoundTrip() {
        Random r = new Random(7);
        for (int i = 0; i < 500; i++) {
            BondTerms t = randomBond(r);
            LocalDate s = randomSettle(t, r);
            double y = 0.005 + r.nextDouble() * 0.195;
            PricingResult p = engine.priceFromYield(t, s, y);
            PricingResult back = engine.priceFromCleanPrice(t, s, p.cleanPrice().doubleValue());
            assertEquals(y, back.yieldToMaturity(), 1e-8, "bond #" + i);
        }
    }

    @Test void priceStrictlyDecreasesAsYieldRises() {
        BondTerms t = bond("0.07", 2, "2020-01-15", "2040-01-15", DayCount.ACT_ACT_ICMA);
        double prev = Double.MAX_VALUE;
        for (double y = -0.02; y <= 0.30; y += 0.005) {
            double p = engine.priceFromYield(t, d("2024-04-20"), y).dirtyPrice().doubleValue();
            assertTrue(p < prev, "not decreasing at y=" + y);
            prev = p;
        }
    }

    @Test void durationAndConvexityMatchNumericalDerivatives() {
        BondTerms t = bond("0.065", 2, "2020-01-15", "2035-01-15", DayCount.THIRTY_360);
        LocalDate s = d("2024-05-02");
        double y = 0.07, h = 1e-3;
        PricingResult m = engine.priceFromYield(t, s, y);
        double p0 = m.dirtyPrice().doubleValue();
        double pu = engine.priceFromYield(t, s, y + h).dirtyPrice().doubleValue();
        double pd = engine.priceFromYield(t, s, y - h).dirtyPrice().doubleValue();
        assertEquals(-(pu - pd) / (2 * h) / p0, m.modifiedDuration(), 1e-3 * m.modifiedDuration());
        assertEquals((pu - 2 * p0 + pd) / (h * h) / p0, m.convexity(), 2e-3 * m.convexity());
        assertTrue(m.convexity() > 0);
        assertTrue(m.macaulayDuration() > m.modifiedDuration());
    }

    @Test void identicalInputsGiveIdenticalOutputsAcrossThreads() throws Exception {
        BondTerms t = bond("0.0825", 2, "2019-06-30", "2034-06-30", DayCount.ACT_365F);
        String expected = engine.priceFromYield(t, d("2024-02-10"), 0.0712).toString();
        Thread[] ts = new Thread[8];
        boolean[] ok = new boolean[8];
        for (int i = 0; i < ts.length; i++) {
            final int k = i;
            ts[i] = new Thread(() -> {
                boolean good = true;
                for (int n = 0; n < 2000; n++)
                    good &= expected.equals(engine.priceFromYield(t, d("2024-02-10"), 0.0712).toString());
                ok[k] = good;
            });
            ts[i].start();
        }
        for (Thread th : ts) th.join();
        for (boolean b : ok) assertTrue(b);
    }

    // ---- edge cases & adversarial inputs -------------------------------------------

    @Test void settlementOnIssueDateAndDayBeforeMaturityAreValid() {
        BondTerms t = bond("0.06", 2, "2020-01-15", "2025-01-15", DayCount.ACT_ACT_ICMA);
        assertNotNull(engine.priceFromYield(t, d("2020-01-15"), 0.06));
        PricingResult last = engine.priceFromYield(t, d("2025-01-14"), 0.06);
        // one day left in a 184-day period: 103 discounted by (1.03)^(-1/184)
        assertEquals(103.0 * Math.pow(1.03, -1.0 / 184.0), last.dirtyPrice().doubleValue(), 1e-6);
    }

    @Test void negativeAndNearZeroYields() {
        BondTerms t = bond("0.02", 1, "2020-01-01", "2030-01-01", DayCount.THIRTY_360);
        PricingResult neg = engine.priceFromYield(t, d("2025-01-01"), -0.01);
        assertTrue(neg.cleanPrice().doubleValue() > 100.0);
        PricingResult zero = engine.priceFromYield(t, d("2025-01-01"), 0.0);
        assertEquals(110.0, zero.cleanPrice().doubleValue(), 1e-8);    // 5 coupons of 2 + 100
        assertEquals(-0.01, engine.priceFromCleanPrice(t, d("2025-01-01"), neg.cleanPrice().doubleValue()).yieldToMaturity(), 1e-8);
    }

    @Test void veryLongAndVeryShortBonds() {
        BondTerms longBond = bond("0.07", 2, "2024-01-15", "2074-01-15", DayCount.THIRTY_360);
        PricingResult l = engine.priceFromYield(longBond, d("2024-01-15"), 0.07);
        assertEquals(100.0, l.cleanPrice().doubleValue(), 1e-6);
        BondTerms shortBond = bond("0.07", 12, "2024-01-15", "2024-02-15", DayCount.ACT_360);
        assertNotNull(engine.priceFromYield(shortBond, d("2024-01-20"), 0.07));
    }

    @Test void illegalInputsFailCleanly() {
        BondTerms t = bond("0.06", 2, "2020-01-15", "2025-01-15", DayCount.THIRTY_360);
        assertThrows(PricingException.class, () -> engine.priceFromYield(t, d("2025-01-15"), 0.06));
        assertThrows(PricingException.class, () -> engine.priceFromYield(t, d("2019-12-31"), 0.06));
        assertThrows(PricingException.class, () -> engine.priceFromYield(t, d("2022-01-01"), Double.NaN));
        assertThrows(PricingException.class, () -> engine.priceFromYield(t, d("2022-01-01"), -2.0));
        assertThrows(PricingException.class, () -> engine.priceFromCleanPrice(t, d("2022-01-01"), -5));
        assertThrows(PricingException.class, () -> engine.priceFromCleanPrice(t, d("2022-01-01"), 1e30));
        assertThrows(PricingException.class, () -> engine.priceFromCleanPrice(t, d("2022-01-15"), 1e-12));   // coupon date: accrued = 0
        assertThrows(PricingException.class, () -> engine.priceFromCleanPrice(t, d("2022-01-01"), Double.NaN));
    }

    @Test void scheduleCacheReusesIdenticalTermSheets() {
        BondTerms a = bond("0.06", 2, "2020-01-15", "2025-01-15", DayCount.THIRTY_360);
        BondTerms same = bond("0.06", 2, "2020-01-15", "2025-01-15", DayCount.THIRTY_360);
        PricingEngine e = new PricingEngine();
        e.priceFromYield(a, d("2021-01-01"), 0.05);
        e.priceFromYield(same, d("2022-01-01"), 0.07);
        assertEquals(1, e.cachedSchedules());
    }
}
