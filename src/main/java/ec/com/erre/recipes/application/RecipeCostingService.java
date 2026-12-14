package ec.com.erre.recipes.application;

import ec.com.erre.recipes.domain.CostSettings;
import ec.com.erre.recipes.domain.IndirectCostKind;
import ec.com.erre.recipes.domain.RecipeMode;
import ec.com.erre.recipes.domain.RecipeVersion;
import ec.com.erre.recipes.domain.port.IngredientRepository;
import ec.com.erre.recipes.domain.port.RecipeRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Works out the cost of a recipe (discovery of recetas, section 1), always from the data:
 *
 * <ul>
 *   <li>a line of an item: quantity × (average cost ÷ yield of the item), with or without VAT
 *   <li>a line of a sub-recipe: quantity × its cost per base unit. A BATCH already produced costs
 *       what inventory says it cost (the real cost of its batches); otherwise, and for TO_ORDER,
 *       (its ingredients + its minutes) ÷ its yield
 *   <li>indirect = minutes × cost per minute + amounts per portion + percents of the ingredients
 *   <li>total = (ingredients + indirect) × (1 + contingency); minimum price = cost per portion ÷
 *       target food cost
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class RecipeCostingService {

    private static final int MONEY_SCALE = 6;
    private static final int UNIT_COST_SCALE = 8;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final RecipeService recipes;
    private final RecipeRepository stored;
    private final IngredientRepository ingredients;
    private final CostSettingsService settings;

    public RecipeCostingService(
            RecipeService recipes,
            RecipeRepository stored,
            IngredientRepository ingredients,
            CostSettingsService settings) {
        this.recipes = recipes;
        this.stored = stored;
        this.ingredients = ingredients;
        this.settings = settings;
    }

    /** The cost of the current version, or of {@code version} if it is not null. */
    public RecipeCost cost(UUID recipeId, Integer version) {
        var details = recipes.details(recipeId, version);
        var config = settings.get();
        var formula = details.version().formula();

        var lines = new ArrayList<RecipeCost.LineCost>();
        var ingredientTotal = BigDecimal.ZERO;
        boolean complete = true;
        var subRecipes = new HashMap<UUID, UnitCost>();
        for (var line : details.lines()) {
            var unitCost =
                    costPerUnit(
                            line.line().itemId(), line.line().recipeId(), config, subRecipes, 1);
            if (unitCost == null) {
                complete = false;
                lines.add(new RecipeCost.LineCost(line, RecipeCost.Source.MISSING, null, zero()));
                continue;
            }
            var cost = money(line.line().quantity().multiply(unitCost.value()));
            ingredientTotal = ingredientTotal.add(cost);
            lines.add(new RecipeCost.LineCost(line, unitCost.source(), unitCost.value(), cost));
        }

        var portions = formula.portions();
        var labor = money(config.costPerMinute().multiply(BigDecimal.valueOf(formula.minutes())));
        var indirect = new ArrayList<RecipeCost.IndirectCostAmount>();
        var indirectTotal = BigDecimal.ZERO;
        for (var cost : config.indirectCosts()) {
            var amount =
                    cost.kind() == IndirectCostKind.PER_PORTION
                            ? money(cost.value().multiply(portions))
                            : money(ingredientTotal.multiply(cost.value()).divide(HUNDRED));
            indirect.add(
                    new RecipeCost.IndirectCostAmount(
                            cost.name(), cost.kind(), cost.value(), amount));
            indirectTotal = indirectTotal.add(amount);
        }
        var subtotal = ingredientTotal.add(labor).add(indirectTotal);
        var contingency = money(subtotal.multiply(config.contingencyPercent()).divide(HUNDRED));
        var total = subtotal.add(contingency);
        var perPortion = total.divide(portions, MONEY_SCALE, RoundingMode.HALF_UP);
        var minimumPrice =
                perPortion
                        .multiply(HUNDRED)
                        .divide(config.targetFoodCostPercent(), 2, RoundingMode.UP);
        return new RecipeCost(
                details,
                config.costBasis(),
                complete,
                lines,
                ingredientTotal,
                labor,
                indirect,
                contingency,
                total,
                portions,
                perPortion,
                config.targetFoodCostPercent(),
                minimumPrice);
    }

    private record UnitCost(RecipeCost.Source source, BigDecimal value) {}

    /**
     * Cost per base unit of an item or a sub-recipe; null when an item has no cost yet. Each
     * sub-recipe is worked out once per costing ({@code subRecipes}), however many recipes use it.
     */
    private UnitCost costPerUnit(
            UUID itemId,
            UUID recipeId,
            CostSettings config,
            Map<UUID, UnitCost> subRecipes,
            int depth) {
        if (itemId != null) {
            var inventory = itemCost(itemId, config);
            return inventory == null ? null : new UnitCost(RecipeCost.Source.INVENTORY, inventory);
        }
        if (subRecipes.containsKey(recipeId)) {
            return subRecipes.get(recipeId);
        }
        var cost = subRecipeCost(recipeId, config, subRecipes, depth);
        subRecipes.put(recipeId, cost);
        return cost;
    }

    private UnitCost subRecipeCost(
            UUID recipeId, CostSettings config, Map<UUID, UnitCost> subRecipes, int depth) {
        var sub = stored.findById(recipeId).orElse(null);
        if (sub == null || depth > RecipeService.DEPTH_MAX) {
            return null;
        }
        if (sub.mode() == RecipeMode.BATCH) {
            var produced = itemCost(sub.producedItemId(), config);
            if (produced != null && produced.signum() > 0) {
                return new UnitCost(RecipeCost.Source.INVENTORY, produced);
            }
        }
        var version = stored.findVersion(sub.id(), sub.currentVersion()).orElse(null);
        if (version == null) {
            return null;
        }
        var theoretical = theoreticalPerUnit(version, config, subRecipes, depth);
        return theoretical == null ? null : new UnitCost(RecipeCost.Source.RECIPE, theoretical);
    }

    /** (ingredients + minutes) ÷ yield of a sub-recipe; null if any of its lines has no cost. */
    private BigDecimal theoreticalPerUnit(
            RecipeVersion version, CostSettings config, Map<UUID, UnitCost> subRecipes, int depth) {
        var formula = version.formula();
        var sum = config.costPerMinute().multiply(BigDecimal.valueOf(formula.minutes()));
        for (var line : formula.lines()) {
            var unitCost =
                    costPerUnit(line.itemId(), line.recipeId(), config, subRecipes, depth + 1);
            if (unitCost == null) {
                return null;
            }
            sum = sum.add(line.quantity().multiply(unitCost.value()));
        }
        return sum.divide(formula.yieldQuantity(), UNIT_COST_SCALE, RoundingMode.HALF_UP);
    }

    /** Average cost of the item ÷ its yield; null while inventory has not sent the item or cost. */
    private BigDecimal itemCost(UUID itemId, CostSettings config) {
        var entry = ingredients.findById(itemId).orElse(null);
        if (entry == null || entry.cost() == null) {
            return null;
        }
        return entry.cost()
                .average(config.costBasis())
                .multiply(HUNDRED)
                .divide(entry.ingredient().yieldPercent(), UNIT_COST_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(MONEY_SCALE);
    }
}
