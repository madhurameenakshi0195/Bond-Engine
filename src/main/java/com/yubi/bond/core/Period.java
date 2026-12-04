package com.yubi.bond.core;

import java.math.BigDecimal;
import java.time.LocalDate;

public record Period(
        LocalDate accrualStart,
        LocalDate accrualEnd,
        LocalDate nominalStart,   // start of the regular period (differs from accrualStart on a stub)
        LocalDate paymentDate,    // business-day adjusted accrualEnd
        BigDecimal couponAmount,  // in face-value currency
        BigDecimal couponPer100,  // per 100 of face
        BigDecimal principal) {}
