package ec.com.erre.recipes.application;

import ec.com.erre.recipes.domain.CostBasis;
import ec.com.erre.recipes.domain.IndirectCostKind;
import ec.com.erre.recipes.domain.RecipeLine;
import java.math.BigDecimal;
import java.util.List;

/**
 * The cost of one version of a recipe, worked out now from the copy of inventory and the cost
 * settings (it is never stored, so it is never old).
 *
 * @param basis with or without VAT, as the business costs
 * @param complete false when a line has no cost yet (inventory has not sent it): the total is short
 * @param ingredients sum of the lines
 * @param labor minutes × cost per minute
 * @param indirect each indirect cost of the business for this batch
 * @param contingency (ingredients + labor + indirect) × contingency
 * @param total of one batch of the recipe
 * @param costPerPortion total ÷ portions
 * @param minimumPrice cost per portion ÷ target food cost, up to the cent: the least it may sell
 *     for
 */
public record RecipeCost(
        RecipeDetails recipe,
        CostBasis basis,
        boolean complete,
        List<LineCost> lines,
        BigDecimal ingredients,
        BigDecimal labor,
        List<IndirectCostAmount> indirect,
        BigDecimal contingency,
        BigDecimal total,
        BigDecimal portions,
        BigDecimal costPerPortion,
        BigDecimal targetFoodCostPercent,
        BigDecimal minimumPrice) {

    /** Where the cost of a line comes from. */
    public enum Source {
        /** The average cost of the item in inventory, divided by its yield. */
        INVENTORY,
        /** Worked out from the sub-recipe: what a BATCH has not produced yet, or a TO_ORDER. */
        RECIPE,
        /** Inventory has not sent the cost of the item: the line counts as 0. */
        MISSING
    }

    /**
     * @param costPerUnit per base unit of what the line uses; null when MISSING
     * @param cost quantity × cost per unit; 0 when MISSING
     */
    public record LineCost(
            RecipeDetails.Line line, Source source, BigDecimal costPerUnit, BigDecimal cost) {

        public RecipeLine recipeLine() {
            return line.line();
        }
    }

    public record IndirectCostAmount(
            String name, IndirectCostKind kind, BigDecimal value, BigDecimal amount) {}
}
