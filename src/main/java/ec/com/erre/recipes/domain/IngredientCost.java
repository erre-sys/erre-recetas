package ec.com.erre.recipes.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * The costs of an item per base unit, copied from {@code inventory.item-cost.changed}. Kept apart
 * from {@link Ingredient}: a cost may arrive before the item it belongs to.
 *
 * @param lastCost null until the first purchase
 * @param asOf when inventory changed them: an older copy never replaces a newer one
 */
public record IngredientCost(
        UUID itemId,
        BigDecimal averageCost,
        BigDecimal averageCostWithVat,
        BigDecimal lastCost,
        BigDecimal lastCostWithVat,
        Instant asOf) {

    public IngredientCost {
        if (itemId == null || asOf == null) {
            throw new IllegalArgumentException("Item id and asOf are required");
        }
        if (averageCost == null
                || averageCostWithVat == null
                || averageCost.signum() < 0
                || averageCostWithVat.signum() < 0) {
            throw new IllegalArgumentException("Average costs are required and not negative");
        }
    }

    /** The average cost the business costs with: with or without VAT. */
    public BigDecimal average(CostBasis basis) {
        return basis == CostBasis.WITH_VAT ? averageCostWithVat : averageCost;
    }
}
