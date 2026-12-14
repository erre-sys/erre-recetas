package ec.com.erre.recipes.domain;

/**
 * How a recipe reaches the plate.
 *
 * <ul>
 *   <li>{@code BATCH} ("tanda"): produced ahead, with stock in inventory (a ragú, a frozen dish).
 *       It makes a PREPARED item, and a dish that uses it consumes that item, not its ingredients.
 *   <li>{@code TO_ORDER} ("al momento"): made when it is served (a vinaigrette, a sandwich). A dish
 *       that uses it consumes its ingredients.
 * </ul>
 */
public enum RecipeMode {
    BATCH,
    TO_ORDER
}
