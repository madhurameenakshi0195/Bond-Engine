package com.yubi.bond.core;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

/** Prices many bonds in parallel. Output order == input order; one bad item never fails the batch. */
public final class BatchPricer {

    public record Item(String id, BondTerms terms, LocalDate settlement, Double yield, Double cleanPrice) {}

    public record Outcome(String id, PricingResult result, String error, String errorField) {}

    private final PricingEngine engine;

    public BatchPricer(PricingEngine engine) { this.engine = engine; }

    public PricingResult priceOrThrow(Item item) {
        if (item == null || item.terms() == null) throw new PricingException("terms", "terms are required");
        if ((item.yield() == null) == (item.cleanPrice() == null))
            throw new PricingException("yield", "provide exactly one of yield or cleanPrice");
        return item.yield() != null
                ? engine.priceFromYield(item.terms(), item.settlement(), item.yield())
                : engine.priceFromCleanPrice(item.terms(), item.settlement(), item.cleanPrice());
    }

    public List<Outcome> priceAll(List<Item> items) {
        Outcome[] out = new Outcome[items.size()];
        IntStream.range(0, out.length).parallel().forEach(i -> out[i] = priceOne(items.get(i)));
        return List.of(out);
    }

    private Outcome priceOne(Item item) {
        String id = item == null ? null : item.id();
        try {
            return new Outcome(id, priceOrThrow(item), null, null);
        } catch (RuntimeException e) {
            return new Outcome(id, null, e.getMessage(), e instanceof PricingException pe ? pe.field() : null);
        }
    }
}