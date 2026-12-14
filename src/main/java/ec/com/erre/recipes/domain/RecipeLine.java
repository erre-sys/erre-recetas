package ec.com.erre.recipes.domain;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * One ingredient of a version of a recipe: an item of inventory or another recipe, with its
 * quantity in base units (g, ml, unit) of what it uses.
 *
 * @param itemId the item, for an ingredient; null for a recipe
 * @param recipeId the sub-recipe; null for an ingredient
 */
public record RecipeLine(UUID itemId, UUID recipeId, BigDecimal quantity) {

    public RecipeLine {
        if ((itemId == null) == (recipeId == null)) {
            throw new IllegalArgumentException("A line uses an item or a recipe, one of them");
        }
        if (quantity == null || quantity.signum() <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }
    }

    public static RecipeLine ofItem(UUID itemId, BigDecimal quantity) {
        return new RecipeLine(itemId, null, quantity);
    }

    public static RecipeLine ofRecipe(UUID recipeId, BigDecimal quantity) {
        return new RecipeLine(null, recipeId, quantity);
    }

    public boolean isRecipe() {
        return recipeId != null;
    }
}
