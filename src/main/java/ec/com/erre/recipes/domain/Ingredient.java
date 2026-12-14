package ec.com.erre.recipes.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * An item of erre-inventario as recipes needs it, copied from {@code inventory.item.changed}.
 * Recipes never asks inventory online: it costs with this copy.
 *
 * @param stockUnit code of its base unit (g, ml, unit)
 * @param gramsPerUnit for COUNT items, how much one weighs; may be null
 * @param yieldPercent how much is usable after cleaning: 80 means 1 kg gives 800 g
 * @param portionSize weight of one portion, for PREPARED items; may be null
 * @param asOf when inventory changed it: an older copy never replaces a newer one
 */
public record Ingredient(
        UUID itemId,
        String name,
        IngredientKind kind,
        UUID categoryId,
        String stockUnit,
        Dimension dimension,
        BigDecimal gramsPerUnit,
        BigDecimal yieldPercent,
        BigDecimal portionSize,
        boolean tracksLots,
        boolean active,
        Instant asOf) {

    public Ingredient {
        if (itemId == null || asOf == null) {
            throw new IllegalArgumentException("Item id and asOf are required");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Ingredient name is required");
        }
        if (kind == null || dimension == null || stockUnit == null || stockUnit.isBlank()) {
            throw new IllegalArgumentException("Kind, dimension and stock unit are required");
        }
        if (yieldPercent == null
                || yieldPercent.signum() <= 0
                || yieldPercent.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException("Yield must be more than 0 and up to 100");
        }
    }
}
