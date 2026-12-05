package com.yubi.bond.core;

import java.time.LocalDate;

/**
 * Prices a bond from the latest market observation instead of a hand-typed value.
 * If the quote carries a clean price, the price drives the calculation (YTM is solved);
 * otherwise the quoted yield is used.
 */
public final class MarketDataPricer {

    public record Priced(MarketQuote quote, String basis, PricingResult result) {}

    private final MarketDataProvider provider;
    private final PricingEngine engine;

    public MarketDataPricer(MarketDataProvider provider, PricingEngine engine) {
        this.provider = provider;
        this.engine = engine;
    }

    public MarketDataProvider provider() { return provider; }

    public Priced price(String bondId, BondTerms terms, LocalDate settlement) {
        if (terms == null) throw new PricingException("terms", "terms are required");
        MarketQuote q = provider.latest(bondId)
                .orElseThrow(() -> new PricingException("bondId", "no market quote for bondId '" + bondId + "'"));
        return q.cleanPrice() != null
                ? new Priced(q, "cleanPrice", engine.priceFromCleanPrice(terms, settlement, q.cleanPrice()))
                : new Priced(q, "yield", engine.priceFromYield(terms, settlement, q.yield()));
    }
}
