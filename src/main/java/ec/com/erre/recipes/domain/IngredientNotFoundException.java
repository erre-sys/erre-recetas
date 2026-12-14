package ec.com.erre.recipes.domain;

import java.util.UUID;

/** No copy of that item: inventory has not sent it, or it does not exist. */
public class IngredientNotFoundException extends RuntimeException {

    public IngredientNotFoundException(UUID itemId) {
        super("Ingredient not found: " + itemId);
    }
}
