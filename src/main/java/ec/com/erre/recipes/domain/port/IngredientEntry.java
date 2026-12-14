package ec.com.erre.recipes.domain.port;

import ec.com.erre.recipes.domain.Ingredient;
import ec.com.erre.recipes.domain.IngredientCost;

/**
 * An ingredient with its costs.
 *
 * @param cost null while inventory has not sent the costs of the item
 */
public record IngredientEntry(Ingredient ingredient, IngredientCost cost) {}
