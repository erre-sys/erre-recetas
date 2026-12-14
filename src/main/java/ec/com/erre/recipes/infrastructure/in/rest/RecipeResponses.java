package ec.com.erre.recipes.infrastructure.in.rest;

import ec.com.erre.recipes.application.RecipeCost;
import ec.com.erre.recipes.application.RecipeDetails;
import ec.com.erre.recipes.domain.CostBasis;
import ec.com.erre.recipes.domain.Decimals;
import ec.com.erre.recipes.domain.IndirectCostKind;
import ec.com.erre.recipes.domain.Recipe;
import ec.com.erre.recipes.domain.RecipeMode;
import ec.com.erre.recipes.domain.RecipeVersion;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * What the recipes API answers (contract: RecipeSummary, Recipe, RecipeVersionSummary, RecipeCost).
 */
final class RecipeResponses {

    private RecipeResponses() {}

    /** A quantity in its base unit: {"quantity": "2500", "unit": "g"}. */
    record Amount(String quantity, String unit) {}

    record Summary(
            UUID id,
            String name,
            RecipeMode mode,
            UUID producedItemId,
            List<UUID> mealTimeIds,
            String author,
            boolean active,
            int currentVersion) {

        static Summary from(Recipe recipe) {
            return new Summary(
                    recipe.id(),
                    recipe.name(),
                    recipe.mode(),
                    recipe.producedItemId(),
                    recipe.mealTimeIds().stream().sorted().toList(),
                    recipe.author(),
                    recipe.active(),
                    recipe.currentVersion());
        }
    }

    record Line(UUID itemId, UUID recipeId, String name, Amount quantity) {

        static Line from(RecipeDetails.Line line) {
            return new Line(
                    line.line().itemId(),
                    line.line().recipeId(),
                    line.name(),
                    new Amount(Decimals.plain(line.line().quantity()), line.unit()));
        }
    }

    record Version(
            int number,
            Instant validFrom,
            String createdBy,
            Amount yield,
            Amount portionSize,
            String portions,
            int minutes,
            String note,
            List<Line> lines) {}

    record Details(
            UUID id,
            String name,
            RecipeMode mode,
            UUID producedItemId,
            List<UUID> mealTimeIds,
            String author,
            boolean active,
            int currentVersion,
            Version version) {

        static Details from(RecipeDetails details) {
            var recipe = details.recipe();
            var version = details.version();
            var formula = version.formula();
            var unit = details.yieldUnit();
            return new Details(
                    recipe.id(),
                    recipe.name(),
                    recipe.mode(),
                    recipe.producedItemId(),
                    recipe.mealTimeIds().stream().sorted().toList(),
                    recipe.author(),
                    recipe.active(),
                    recipe.currentVersion(),
                    new Version(
                            version.number(),
                            version.validFrom(),
                            version.createdBy(),
                            new Amount(Decimals.plain(formula.yieldQuantity()), unit),
                            new Amount(Decimals.plain(formula.portionSize()), unit),
                            Decimals.plain(formula.portions()),
                            formula.minutes(),
                            formula.note(),
                            details.lines().stream().map(Line::from).toList()));
        }
    }

    record VersionSummary(int number, Instant validFrom, String createdBy, String portions) {

        static VersionSummary from(RecipeVersion version) {
            return new VersionSummary(
                    version.number(),
                    version.validFrom(),
                    version.createdBy(),
                    Decimals.plain(version.formula().portions()));
        }
    }

    record LineCost(
            UUID itemId,
            UUID recipeId,
            String name,
            Amount quantity,
            RecipeCost.Source source,
            String costPerUnit,
            String cost) {

        static LineCost from(RecipeCost.LineCost line) {
            var shown = Line.from(line.line());
            return new LineCost(
                    shown.itemId(),
                    shown.recipeId(),
                    shown.name(),
                    shown.quantity(),
                    line.source(),
                    Decimals.plain(line.costPerUnit()),
                    Decimals.plain(line.cost()));
        }
    }

    record Indirect(String name, IndirectCostKind kind, String value, String amount) {}

    record Cost(
            UUID recipeId,
            int version,
            CostBasis basis,
            boolean complete,
            List<LineCost> lines,
            String ingredients,
            String labor,
            List<Indirect> indirect,
            String contingency,
            String total,
            String portions,
            String costPerPortion,
            String targetFoodCostPercent,
            String minimumPrice) {

        static Cost from(RecipeCost cost) {
            return new Cost(
                    cost.recipe().recipe().id(),
                    cost.recipe().version().number(),
                    cost.basis(),
                    cost.complete(),
                    cost.lines().stream().map(LineCost::from).toList(),
                    Decimals.plain(cost.ingredients()),
                    Decimals.plain(cost.labor()),
                    cost.indirect().stream()
                            .map(item ->
                                    new Indirect(
                                            item.name(),
                                            item.kind(),
                                            Decimals.plain(item.value()),
                                            Decimals.plain(item.amount())))
                            .toList(),
                    Decimals.plain(cost.contingency()),
                    Decimals.plain(cost.total()),
                    Decimals.plain(cost.portions()),
                    Decimals.plain(cost.costPerPortion()),
                    Decimals.plain(cost.targetFoodCostPercent()),
                    Decimals.plain(cost.minimumPrice()));
        }
    }
}
