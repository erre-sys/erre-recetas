package ec.com.erre.recipes.domain;

import java.math.BigDecimal;
import java.util.UUID;

/** What a batch takes from inventory: an item and how much, in its base unit (g, ml, unit). */
public record Consumption(UUID itemId, BigDecimal quantity, String unit) {

    public Consumption {
        if (itemId == null || quantity == null || quantity.signum() <= 0 || unit == null) {
            throw new IllegalArgumentException("A consumption has an item and a quantity over 0");
        }
    }
}
