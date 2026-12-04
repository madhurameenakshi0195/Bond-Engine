package com.yubi.bond.core;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;


final class ScheduleCache {
    record Schedule(List<Period> periods, double[] couponPer100) {}

    private static final long MAX_PERIODS = 400_000;     // roughly 100 MB worst case
    private final ConcurrentHashMap<BondTerms, Schedule> map = new ConcurrentHashMap<>();
    private final AtomicLong weight = new AtomicLong();

    Schedule get(BondTerms terms) {
        Schedule s = map.get(terms);
        if (s != null) return s;
        List<Period> periods = ScheduleGenerator.generate(terms);
        double[] cpn = new double[periods.size()];
        for (int i = 0; i < cpn.length; i++) cpn[i] = periods.get(i).couponPer100().doubleValue();
        s = new Schedule(periods, cpn);
        if (weight.addAndGet(cpn.length) > MAX_PERIODS) {
            map.clear();
            weight.set(cpn.length);
        }
        map.put(terms, s);
        return s;
    }

    int size() { return map.size(); }
}
