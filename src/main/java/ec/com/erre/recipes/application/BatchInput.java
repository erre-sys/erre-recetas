package ec.com.erre.recipes.application;

import java.time.LocalDate;
import java.util.UUID;

/**
 * A batch to register.
 *
 * @param quantity what it makes, in a unit of the dimension the recipe yields
 * @param lotCode optional: inventory names the lot if it is null
 * @param expiryDate required when the item tracks lots, not allowed otherwise
 */
public record BatchInput(
        UUID recipeId, QuantityInput quantity, String lotCode, LocalDate expiryDate, String note) {}
