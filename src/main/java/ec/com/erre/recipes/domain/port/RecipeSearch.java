package ec.com.erre.recipes.domain.port;

import ec.com.erre.recipes.domain.RecipeMode;
import java.util.UUID;

/**
 * Filters of the list of recipes, by name.
 *
 * @param text part of the name, ignoring case and accents; null for all
 * @param mealTimeId only the recipes for that meal time; null for all
 */
public record RecipeSearch(
        String text, RecipeMode mode, UUID mealTimeId, Boolean active, int page, int size) {

    public RecipeSearch {
        if (page < 0 || size < 1) {
            throw new IllegalArgumentException("Page must be 0 or more and size 1 or more");
        }
    }
}
