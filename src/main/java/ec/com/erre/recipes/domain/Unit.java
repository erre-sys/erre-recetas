package ec.com.erre.recipes.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * A unit of measure, copied from erre-inventario ({@code inventory.unit.changed}). Recipes store
 * quantities in the base unit (g, ml, unit) and show or read them in any unit of the same
 * dimension.
 *
 * @param baseFactor how many base units it holds: 1 kg = 1000 g
 * @param asOf when inventory changed it: an older copy never replaces a newer one
 */
public record Unit(
        String code,
        String name,
        Dimension dimension,
        BigDecimal baseFactor,
        boolean standard,
        boolean active,
        Instant asOf) {

    /** Quantities in base units keep 3 decimals, like inventory. */
    public static final int QUANTITY_SCALE = 3;

    public Unit {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Unit code is required");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Unit name is required");
        }
        if (dimension == null || asOf == null) {
            throw new IllegalArgumentException("Unit dimension and asOf are required");
        }
        if (baseFactor == null || baseFactor.signum() <= 0) {
            throw new IllegalArgumentException("Base factor must be positive");
        }
    }

    /** {@code quantity} of this unit in its base unit: 1.5 kg → 1500.000 g. */
    public BigDecimal toBase(BigDecimal quantity) {
        return quantity.multiply(baseFactor).setScale(QUANTITY_SCALE, RoundingMode.HALF_UP);
    }
}
