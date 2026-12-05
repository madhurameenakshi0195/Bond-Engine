package com.yubi.bond.core;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Every validation failure names the field that caused it. */
class ErrorFieldTest {
    private final PricingEngine engine = new PricingEngine();
    private final BondTerms bond = TestBonds.bond("0.06", 2, "2020-01-15", "2025-01-15", DayCount.THIRTY_360);

    private static String fieldOf(Runnable r) {
        return assertThrows(PricingException.class, r::run).field();
    }

    @Test void maturityBeforeIssue() {
        assertEquals("maturityDate",
                fieldOf(() -> TestBonds.bond("0.06", 2, "2025-01-01", "2020-01-01", DayCount.ACT_360)));
    }

    @Test void termSheetFields() {
        assertEquals("couponRate", fieldOf(() -> TestBonds.bond("1.5", 2, "2020-01-01", "2025-01-01", DayCount.ACT_360)));
        assertEquals("frequency", fieldOf(() -> TestBonds.bond("0.06", 5, "2020-01-01", "2025-01-01", DayCount.ACT_360)));
    }

    @Test void pricingInputFields() {
        LocalDate ok = LocalDate.parse("2022-01-01");
        assertEquals("yield", fieldOf(() -> engine.priceFromYield(bond, ok, 9.0)));
        assertEquals("cleanPrice", fieldOf(() -> engine.priceFromCleanPrice(bond, ok, -5)));
        assertEquals("cleanPrice", fieldOf(() -> engine.priceFromCleanPrice(bond, ok, 1e30)));
        assertEquals("settlement", fieldOf(() -> engine.priceFromYield(bond, LocalDate.parse("2025-01-15"), 0.06)));
        assertEquals("settlement", fieldOf(() -> engine.priceFromYield(bond, LocalDate.parse("2019-12-31"), 0.06)));
        assertEquals("settlement", fieldOf(() -> engine.priceFromYield(bond, null, 0.06)));
    }

    @Test void batchOutcomeCarriesTheFieldInPlace() {
        var batch = new BatchPricer(engine);
        var bad = new BatchPricer.Item("bad", bond, LocalDate.parse("2026-01-01"), 0.06, null);
        var good = new BatchPricer.Item("good", bond, LocalDate.parse("2022-01-01"), 0.06, null);
        var out = batch.priceAll(List.of(good, bad));
        assertNull(out.get(0).error());
        assertEquals("settlement", out.get(1).errorField());
        assertNotNull(out.get(1).error());
    }
}
