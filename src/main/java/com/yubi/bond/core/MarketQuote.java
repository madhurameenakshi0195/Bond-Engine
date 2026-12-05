package com.yubi.bond.core;

import java.time.Instant;

/**
 * One market observation for a bond: a quoted yield and/or a quoted clean price (per 100 of face),
 * when it was observed and where it came from. Immutable and validated on construction.
 */
public record MarketQuote(String bondId, Double yield, Double cleanPrice, Instant observedAt, String source) {

    public MarketQuote {
        if (bondId == null || bondId.isBlank()) throw new PricingException("bondId", "bondId is required");
        if (yield == null && cleanPrice == null)
            throw new PricingException("yield", "a market quote needs a yield or a clean price");
        if (yield != null && !Double.isFinite(yield)) throw new PricingException("yield", "yield must be finite");
        if (cleanPrice != null && !(Double.isFinite(cleanPrice) && cleanPrice > 0))
            throw new PricingException("cleanPrice", "clean price must be a positive finite number");
        if (observedAt == null) throw new PricingException("observedAt", "observation timestamp is required");
        if (source == null || source.isBlank()) throw new PricingException("source", "data source is required");
        bondId = bondId.trim();
        source = source.trim();
    }
}
