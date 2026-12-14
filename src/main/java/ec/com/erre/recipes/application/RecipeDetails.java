package ec.com.erre.recipes.application;

import ec.com.erre.recipes.domain.Recipe;
import ec.com.erre.recipes.domain.RecipeLine;
import ec.com.erre.recipes.domain.RecipeVersion;
import java.util.List;

/**
 * A recipe with one of its versions, ready to show: the name of what each line uses and the base
 * unit of every quantity.
 *
 * @param yieldUnit the base unit of the yield and the portion (g, ml, unit)
 */
public record RecipeDetails(
        Recipe recipe, RecipeVersion version, String yieldUnit, List<Line> lines) {

    /**
     * @param name of the item or the sub-recipe
     * @param unit the base unit of the quantity
     */
    public record Line(RecipeLine line, String name, String unit) {}
}
