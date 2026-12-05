package com.yubi.bond.core;

import static com.yubi.bond.core.TestBonds.*;
import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class BatchAndElasticityTest {
    private static LocalDate d(String s) { return LocalDate.parse(s); }

    @Test void batchPreservesOrderAndIsolatesFailures() {
        PricingEngine engine = new PricingEngine();
        BatchPricer batch = new BatchPricer(engine);
        BondTerms t = bond("0.06", 2, "2020-01-15", "2025-01-15", DayCount.THIRTY_360);
        List<BatchPricer.Item> items = List.of(
                new BatchPricer.Item("ok-yield", t, d("2022-01-15"), 0.06, null),
                new BatchPricer.Item("neither", t, d("2022-01-15"), null, null),
                new BatchPricer.Item("both", t, d("2022-01-15"), 0.06, 100.0),
                new BatchPricer.Item("bad-date", t, d("2030-01-01"), 0.06, null),
                new BatchPricer.Item("ok-price", t, d("2022-01-15"), null, 100.0));
        List<BatchPricer.Outcome> out = batch.priceAll(items);
        assertEquals(5, out.size());
        assertEquals("ok-yield", out.get(0).id());
        assertNotNull(out.get(0).result());
        assertNotNull(out.get(1).error());
        assertNotNull(out.get(2).error());
        assertNotNull(out.get(3).error());
        assertNull(out.get(4).error());
        assertEquals(0.06, out.get(4).result().yieldToMaturity(), 1e-8);
    }

    @Test void parallelBatchEqualsSequentialPricing() {
        PricingEngine engine = new PricingEngine();
        Random r = new Random(99);
        List<BatchPricer.Item> items = new ArrayList<>();
        for (int i = 0; i < 2000; i++) {
            BondTerms t = randomBond(r);
            items.add(new BatchPricer.Item("b" + i, t, randomSettle(t, r), 0.01 + r.nextDouble() * 0.12, null));
        }
        List<BatchPricer.Outcome> par = new BatchPricer(engine).priceAll(items);
        PricingEngine fresh = new PricingEngine();
        for (int i = 0; i < items.size(); i++) {
            BatchPricer.Item it = items.get(i);
            PricingResult seq = fresh.priceFromYield(it.terms(), it.settlement(), it.yield());
            assertEquals(seq, par.get(i).result(), "item " + i);   // record equality: bit-identical
            assertEquals(it.id(), par.get(i).id());
        }
    }

    @Test void constantElasticityDemand() {
        PricingEngine engine = new PricingEngine();
        ElasticityAnalyzer an = new ElasticityAnalyzer(engine);
        BondTerms t = bond("0.07", 2, "2020-01-15", "2030-01-15", DayCount.THIRTY_360);
        LocalDate s = d("2024-01-15");

        ElasticityAnalyzer.Scenario same = an.simulate(t, s, 0.07, 0.07, 1000, -1.5);
        assertEquals(1000.0, same.newQuantity(), 1e-9);
        assertEquals(0.0, same.tradedValueChangePct(), 1e-9);

        ElasticityAnalyzer.Scenario down = an.simulate(t, s, 0.07, 0.09, 1000, -1.5);   // yield up -> price down
        assertTrue(down.priceChangePct() < 0);
        assertEquals(1000 * Math.pow(down.newCleanPrice() / down.baseCleanPrice(), -1.5), down.newQuantity(), 1e-6);
        assertTrue(down.newQuantity() > 1000);                                           // elastic demand rises when price falls
        double md = engine.priceFromYield(t, s, 0.07).modifiedDuration();
        assertEquals(-md * 0.07, down.priceYieldElasticity(), 1e-12);
    }

    @Test void elasticityRejectsBadInputs() {
        ElasticityAnalyzer an = new ElasticityAnalyzer(new PricingEngine());
        BondTerms t = bond("0.07", 2, "2020-01-15", "2030-01-15", DayCount.THIRTY_360);
        assertThrows(PricingException.class, () -> an.simulate(t, d("2024-01-15"), 0.07, 0.08, -1, -1));
        assertThrows(PricingException.class, () -> an.simulate(t, d("2024-01-15"), 0.07, 0.08, 10, Double.NaN));
        assertThrows(PricingException.class,
                () -> an.simulate(
                        t,
                        d("2024-01-15"),
                        0.07,
                        0.08,
                        0,
                        -1.5
                )
        );
    }
}
