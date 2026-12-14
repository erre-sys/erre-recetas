package ec.com.erre.recipes.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * One version of a recipe: its formula from {@code validFrom} on. Never changes once stored.
 *
 * @param createdBy who wrote this version
 */
public record RecipeVersion(
        UUID recipeId, int number, Instant validFrom, RecipeFormula formula, String createdBy) {

    public RecipeVersion {
        if (recipeId == null || number < 1 || validFrom == null || formula == null) {
            throw new IllegalArgumentException(
                    "Recipe, number, validFrom and formula are required");
        }
    }
}
