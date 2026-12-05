package com.yubi.bond.core;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Interest-rate risk: DV01 and a parallel-yield-shift scenario ladder.
 *
 *   DV01 = dirty price x modified duration x 0.0001   (price change for +1 bp, per 100 face; sign: a loss)
 *
 * Each scenario is a FULL REPRICE at (yield + shift) through the engine. For comparison we also show what the
 * duration-only and duration+convexity approximations would have predicted, so the gap (convexity) is visible:
 *   dP ~ -D_mod * P * dy                       (duration)
 *   dP ~ -D_mod * P * dy + 0.5 * C * P * dy^2  (duration + convexity)
 * Shifts that push the yield outside the engine's accepted domain are reported in place with an error.
 */
public final class RiskAnalyzer {
    public static final List<Integer> DEFAULT_SHIFTS_BPS = List.of(-100, -50, 50, 100);
    static final int MAX_SHIFTS = 50;

    public record Scenario(int shiftBps, double newYield,
                           Double cleanPrice, Double priceChange, Double priceChangePct,
                           Double durationEstimateChange, Double durationConvexityEstimateChange,
                           String error) {}

    public record Risk(double yield, double cleanPrice, double dirtyPrice,
                       double modifiedDuration, double convexity,
                       double dv01Per100, double dv01PerFace, double faceValue,
                       List<Scenario> scenarios) {}

    private final PricingEngine engine;

    public RiskAnalyzer(PricingEngine engine) { this.engine = engine; }

    /** {@code base} must be the engine's result for (t, settle); its solved yield is the scenario centre. */
    public Risk analyze(BondTerms t, LocalDate settle, PricingResult base, List<Integer> shiftsBps) {
        List<Integer> shifts = shiftsBps == null || shiftsBps.isEmpty() ? DEFAULT_SHIFTS_BPS : shiftsBps;
        if (shifts.size() > MAX_SHIFTS)
            throw new PricingException("shiftsBps", "at most " + MAX_SHIFTS + " yield shifts per request");
        for (Integer s : shifts)
            if (s == null) throw new PricingException("shiftsBps", "yield shifts must be integers (basis points)");

        double y0 = base.yieldToMaturity();
        double clean0 = base.cleanPrice().doubleValue();
        double dirty0 = base.dirtyPrice().doubleValue();
        double dv01 = dirty0 * base.modifiedDuration() * 0.0001;
        double face = t.faceValue().doubleValue();

        List<Scenario> out = new ArrayList<>(shifts.size());
        for (int bps : shifts) {
            double dy = bps / 10_000.0;
            double y1 = y0 + dy;
            double durEst = -base.modifiedDuration() * dirty0 * dy;
            double convEst = durEst + 0.5 * base.convexity() * dirty0 * dy * dy;
            try {
                double clean1 = engine.priceFromYield(t, settle, y1).cleanPrice().doubleValue();
                out.add(new Scenario(bps, y1, clean1, clean1 - clean0, (clean1 / clean0 - 1.0) * 100.0,
                        durEst, convEst, null));
            } catch (PricingException e) {
                out.add(new Scenario(bps, y1, null, null, null, null, null, e.getMessage()));
            }
        }
        return new Risk(y0, clean0, dirty0, base.modifiedDuration(), base.convexity(),
                dv01, dv01 * face / 100.0, face, List.copyOf(out));
    }
}
