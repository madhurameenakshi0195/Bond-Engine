package com.yubi.bond.core;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PricingResult(
        BigDecimal cleanPrice,
        BigDecimal dirtyPrice,
        BigDecimal accruedInterest,
        double yieldToMaturity,     // annual nominal, compounded at the bond's frequency
        double macaulayDuration,    // years
        double modifiedDuration,    // years
        double convexity,           // years^2
        LocalDate nextCouponDate) {}
