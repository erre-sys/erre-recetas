package ec.com.erre.recipes.domain;

import java.math.BigDecimal;

/**
 * A cost of the business that every recipe carries, besides its ingredients and minutes: the
 * container ({@code PER_PORTION}, an amount), or the waste ({@code PERCENT} of the ingredients).
 */
public record IndirectCost(String name, IndirectCostKind kind, BigDecimal value) {

    public static final int NAME_MAX = 60;

    public IndirectCost {
        if (name == null || name.isBlank() || name.length() > NAME_MAX) {
            throw new IllegalArgumentException("Indirect cost name must have 1 to 60 characters");
        }
        if (kind == null || value == null || value.signum() < 0) {
            throw new IllegalArgumentException("Indirect cost kind and value are required");
        }
        if (kind == IndirectCostKind.PERCENT && value.compareTo(CostSettings.HUNDRED) > 0) {
            throw new IllegalArgumentException("A percent goes up to 100");
        }
    }
}
