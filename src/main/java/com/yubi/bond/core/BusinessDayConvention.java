package com.yubi.bond.core;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Set;

public enum BusinessDayConvention {
    NONE, FOLLOWING, MODIFIED_FOLLOWING;

    public LocalDate adjust(LocalDate date, Set<LocalDate> holidays) {
        if (this == NONE) return date;
        LocalDate f = date;
        while (!isBusinessDay(f, holidays)) f = f.plusDays(1);
        if (this == FOLLOWING || f.getMonth() == date.getMonth()) return f;
        LocalDate p = date;
        while (!isBusinessDay(p, holidays)) p = p.minusDays(1);
        return p;
    }

    static boolean isBusinessDay(LocalDate d, Set<LocalDate> holidays) {
        DayOfWeek w = d.getDayOfWeek();
        return w != DayOfWeek.SATURDAY && w != DayOfWeek.SUNDAY && !holidays.contains(d);
    }
}
