package com.yubi.bond.core;

/**
 * Invalid input or an unsolvable request. Carries the name of the offending field (when known) so the API
 * can say exactly what was wrong, e.g. field = "maturityDate".
 */
public class PricingException extends IllegalArgumentException {
    private final String field;

    public PricingException(String message) { this(null, message); }

    public PricingException(String field, String message) {
        super(message);
        this.field = field;
    }

    /** Name of the offending request field, or null when the problem is not tied to one field. */
    public String field() { return field; }
}
