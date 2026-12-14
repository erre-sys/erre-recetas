package ec.com.erre.recipes.domain.port;

import ec.com.erre.recipes.domain.IngredientKind;

/**
 * Filters of the list of ingredients, by name.
 *
 * @param text part of the name, ignoring case and accents; null for all
 * @param kind null for both
 * @param active null for both
 */
public record IngredientSearch(
        String text, IngredientKind kind, Boolean active, int page, int size) {

    public IngredientSearch {
        if (page < 0 || size < 1) {
            throw new IllegalArgumentException("Page must be 0 or more and size 1 or more");
        }
    }
}
