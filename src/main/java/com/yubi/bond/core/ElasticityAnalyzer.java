package com.yubi.bond.core;

import java.time.LocalDate;


public final class ElasticityAnalyzer {

    public record Scenario(double baseCleanPrice, double newCleanPrice, double priceChangePct,
                           double priceYieldElasticity, double newQuantity, double tradedValueChangePct) {}

    private final PricingEngine engine;

    public ElasticityAnalyzer(PricingEngine engine) { this.engine = engine; }

    public Scenario simulate(BondTerms t, LocalDate settle, double baseYield, double newYield,
                             double baseQuantity, double demandElasticity) {
        if (!Double.isFinite(demandElasticity) ||
                !Double.isFinite(baseQuantity) ||
                baseQuantity <= 0) {

            throw new PricingException(
                    "baseQuantity",
                    "baseQuantity must be greater than 0 and elasticity finite"
            );
        }

        PricingResult base = engine.priceFromYield(t, settle, baseYield);
        PricingResult shocked = engine.priceFromYield(t, settle, newYield);

        double p0 = base.cleanPrice().doubleValue();
        double p1 = shocked.cleanPrice().doubleValue();
        double q1 = baseQuantity * StrictMath.pow(p1 / p0, demandElasticity);
        return new Scenario(p0, p1, (p1 / p0 - 1.0) * 100.0,
                -base.modifiedDuration() * baseYield,
                q1, ((q1 * p1) / (baseQuantity * p0) - 1.0) * 100.0);
    }
}
