package com.yubi.bond.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/**
 * Independent reference values: the worked examples published in Microsoft's documentation for Excel's
 * PRICE, YIELD, DURATION and MDURATION functions (30/360 US and Actual/Actual, semiannual). These do not come
 * from this engine, so they catch errors a self-consistency test cannot (e.g. a wrong accrual or discount rule).
 * Excel needs no issue date, so each bond here is given one on a coupon date, a whole number of years back.
 */
class ReferenceValuesTest {
    private final PricingEngine engine = new PricingEngine();

    private static LocalDate d(String s) { return LocalDate.parse(s); }

    @Test void excelPriceExample() {
        // PRICE(2008-02-15, 2017-11-15, rate 5.75%, yld 6.5%, redemption 100, freq 2, basis 0) = 94.63436162
        BondTerms t = TestBonds.bond("0.0575", 2, "2007-11-15", "2017-11-15", DayCount.THIRTY_360);
        assertEquals(94.63436162, engine.priceFromYield(t, d("2008-02-15"), 0.065).cleanPrice().doubleValue(), 1e-8);
    }

    @Test void excelYieldExample() {
        // YIELD(2008-02-15, 2016-11-15, 5.75%, pr 95.04287, redemption 100, freq 2, basis 0) = 0.065 (6.50%)
        BondTerms t = TestBonds.bond("0.0575", 2, "2007-11-15", "2016-11-15", DayCount.THIRTY_360);
        assertEquals(0.065, engine.priceFromCleanPrice(t, d("2008-02-15"), 95.04287).yieldToMaturity(), 1e-7);
    }

    @Test void excelDurationAndModifiedDurationExample() {
        // DURATION(2008-01-01, 2016-01-01, 8%, yld 9%, freq 2, basis 1) = 5.993775
        // MDURATION(same)                                              = 5.735669
        BondTerms t = TestBonds.bond("0.08", 2, "2007-01-01", "2016-01-01", DayCount.ACT_ACT_ICMA);
        PricingResult r = engine.priceFromYield(t, d("2008-01-01"), 0.09);
        assertEquals(5.993775, r.macaulayDuration(), 1e-5);
        assertEquals(5.735669, r.modifiedDuration(), 1e-5);
    }

    @Test void elasticityWorkedExampleIsAbout929Not930() {
        // Q2 = Q1 * (P2/P1)^e with Q1 = 1000, P2/P1 = 1.05, e = -1.5. Hand arithmetic: 1.05^1.5 = 1.07593,
        // so Q2 = 929.43. (A figure of 930.23 circulating in some write-ups is a rounding slip.)
        BondTerms t = TestBonds.bond("0.06", 2, "2020-01-15", "2030-01-15", DayCount.THIRTY_360);
        double q2 = 1000 * StrictMath.pow(1.05, -1.5);
        assertEquals(929.43, q2, 0.005);
        // and the analyzer applies exactly that formula to the price ratio it computes
        var an = new ElasticityAnalyzer(engine);
        var s = an.simulate(t, d("2024-01-15"), 0.06, 0.05, 1000, -1.5);
        assertEquals(1000 * StrictMath.pow(s.newCleanPrice() / s.baseCleanPrice(), -1.5), s.newQuantity(), 1e-9);
    }
}
