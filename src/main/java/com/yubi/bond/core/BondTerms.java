package com.yubi.bond.core;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

public record BondTerms(
        BigDecimal faceValue,
        BigDecimal couponRate,          // annual, e.g. 0.0825 = 8.25%
        int frequency,                  // coupons per year: 1,2,3,4,6,12
        LocalDate issueDate,
        LocalDate maturityDate,
        DayCount dayCount,
        BusinessDayConvention businessDayConvention,
        Set<LocalDate> holidays) {


    public BondTerms {
        if (faceValue == null || faceValue.signum() <= 0)
            throw new PricingException(
                    "faceValue",
                    "faceValue must be positive"
            );

        if (couponRate == null || couponRate.signum() < 0 ||
                couponRate.compareTo(BigDecimal.ONE) > 0)
            throw new PricingException(
                    "couponRate",
                    "couponRate must be within [0, 1]"
            );

        if (frequency <= 0 || 12 % frequency != 0)
            throw new PricingException(
                    "frequency",
                    "frequency must divide 12 (1,2,3,4,6,12)"
            );

        if (issueDate == null || maturityDate == null ||
                !issueDate.isBefore(maturityDate))
            throw new PricingException(
                    "maturityDate",
                    "maturityDate must be after issueDate"
            );

        if (dayCount == null)
            dayCount = DayCount.THIRTY_360;

        if (businessDayConvention == null)
            businessDayConvention = BusinessDayConvention.NONE;

        holidays = holidays == null ? Set.of() : Set.copyOf(holidays);
    }

}