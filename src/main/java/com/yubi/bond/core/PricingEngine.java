package com.yubi.bond.core;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;


public final class PricingEngine {
    static final double Y_LOW = -0.50;
    static final double Y_HIGH = 5.00;
    private static final int SCALE = 8;
    private static final double TOL = 1e-12;
    private static final int MAX_ITER = 200;

    private final ScheduleCache cache = new ScheduleCache();

    private record Prepared(double[] cf, double w, double accrued, double freq, double guess, LocalDate next) {}

    public PricingResult priceFromYield(BondTerms t, LocalDate settle, double ytm) {
        if (!(ytm >= Y_LOW && ytm <= Y_HIGH))
            throw new PricingException("yield must be within [-50%, +500%]", "provide exactly one of yield or cleanPrice");
        return build(prepare(t, settle), ytm);
    }

    public PricingResult priceFromCleanPrice(BondTerms t, LocalDate settle, double cleanPer100) {
        if (!Double.isFinite(cleanPer100) || cleanPer100 <= 0)
            throw new PricingException("clean price must be a positive finite number", "provide exactly one of yield or cleanPrice");
        Prepared p = prepare(t, settle);
        return build(p, solve(p, cleanPer100 + p.accrued));
    }

    public List<Period> schedule(BondTerms t) { return cache.get(t).periods(); }

    int cachedSchedules() { return cache.size(); }

    // ---------------------------------------------------------------- internals

    private Prepared prepare(BondTerms t, LocalDate settle) {
        if (settle == null) throw new PricingException("settlement date is required", "provide exactly one of yield or cleanPrice");
        if (settle.isBefore(t.issueDate())) throw new PricingException("settlement is before issue date", "provide exactly one of yield or cleanPrice");
        if (!settle.isBefore(t.maturityDate())) throw new PricingException("settlement must be before maturity", "provide exactly one of yield or cleanPrice");

        ScheduleCache.Schedule sch = cache.get(t);
        List<Period> ps = sch.periods();
        int idx = 0;
        while (!ps.get(idx).accrualEnd().isAfter(settle)) idx++;   // exists because settle < maturity
        Period cur = ps.get(idx);

        DayCount dc = t.dayCount();
        double a = (double) dc.days(cur.accrualStart(), settle) / (double) dc.days(cur.accrualStart(), cur.accrualEnd());

        int n = ps.size() - idx;
        double[] cf = new double[n];
        System.arraycopy(sch.couponPer100(), idx, cf, 0, n);
        cf[n - 1] += 100.0;                                          // redemption per 100 of face

        double guess = t.couponRate().signum() == 0 ? 0.05 : t.couponRate().doubleValue();
        return new Prepared(cf, 1.0 - a, sch.couponPer100()[idx] * a, t.frequency(), guess, cur.accrualEnd());
    }

    /** out[0] = dirty price at yield y, out[1] = d(dirty)/dy. */
    private static void eval(Prepared p, double y, double[] out) {
        double v = 1.0 / (1.0 + y / p.freq);
        double df = StrictMath.pow(v, p.w);
        double value = 0, weighted = 0;
        for (int j = 0; j < p.cf.length; j++) {
            double term = p.cf[j] * df;
            value += term;
            weighted += term * (p.w + j);
            df *= v;
        }
        out[0] = value;
        out[1] = -weighted * v / p.freq;
    }

    /** Newton-Raphson safeguarded by a bisection bracket: converges for any monotone price curve. */
    private static double solve(Prepared p, double target) {
        double[] e = new double[2];
        double lo = Y_LOW, hi = Y_HIGH;
        eval(p, lo, e);
        double priceAtLo = e[0];
        eval(p, hi, e);
        if (target > priceAtLo || target < e[0])
            throw new PricingException("price implies a yield outside [-50%, +500%]", "provide exactly one of yield or cleanPrice");

        double y = Math.min(Math.max(p.guess, lo), hi);
        for (int i = 0; i < MAX_ITER; i++) {
            eval(p, y, e);
            double f = e[0] - target;
            if (Math.abs(f) < TOL * Math.max(1.0, Math.abs(target))) return y;
            if (f > 0) lo = y; else hi = y;                          // price falls as yield rises
            if (hi - lo < 1e-15) return y;
            double next = y - f / e[1];
            if (!(next > lo && next < hi)) next = 0.5 * (lo + hi);   // Newton left the bracket -> bisect
            y = next;
        }
        throw new PricingException("yield solver did not converge", "provide exactly one of yield or cleanPrice");
    }

    private static PricingResult build(Prepared p, double y) {
        double v = 1.0 / (1.0 + y / p.freq);
        double df = StrictMath.pow(v, p.w);
        double dirty = 0, tw = 0, cx = 0;
        for (int j = 0; j < p.cf.length; j++) {
            double e = p.w + j;
            double term = p.cf[j] * df;
            dirty += term;
            tw += term * e;
            cx += term * e * (e + 1.0);
            df *= v;
        }
        double mac = tw / dirty / p.freq;
        double mod = mac * v;
        double conv = cx / dirty * v * v / (p.freq * p.freq);

        BigDecimal accrued = money(p.accrued);
        BigDecimal clean = money(dirty - p.accrued);
        return new PricingResult(clean, clean.add(accrued), accrued, y, mac, mod, conv, p.next);
    }

    private static BigDecimal money(double x) {
        return new BigDecimal(x).setScale(SCALE, RoundingMode.HALF_EVEN);
    }
}
