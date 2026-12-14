package ec.com.erre.recipes.application;

import java.util.UUID;

/** One line as it comes: an item or a recipe, and how much in any unit of its dimension. */
public record LineInput(UUID itemId, UUID recipeId, QuantityInput quantity) {}
