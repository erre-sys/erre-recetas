package ec.com.erre.recipes.application;

import static ec.com.erre.recipes.application.RecipeKitchen.formula;
import static ec.com.erre.recipes.application.RecipeKitchen.item;
import static ec.com.erre.recipes.application.RecipeKitchen.recipe;
import static org.assertj.core.api.Assertions.assertThat;

import ec.com.erre.recipes.domain.CostBasis;
import ec.com.erre.recipes.domain.IndirectCost;
import ec.com.erre.recipes.domain.IndirectCostKind;
import ec.com.erre.recipes.domain.RecipeMode;
import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RecipeCostingServiceTest {

    private final RecipeKitchen kitchen = new RecipeKitchen();

    @Test
    void costsARecipeWithLaborIndirectCostsContingencyAndMinimumPrice() {
        var beef = kitchen.purchased("Carne de res", "0.012", "100");
        var tomato = kitchen.purchased("Tomate", "0.002", "80");
        var ragu = kitchen.prepared("Ragú", null);
        kitchen.settings(
                "0.05",
                "5",
                "30",
                CostBasis.WITHOUT_VAT,
                new IndirectCost("Empaque", IndirectCostKind.PER_PORTION, new BigDecimal("0.10")),
                new IndirectCost("Gas", IndirectCostKind.PERCENT, new BigDecimal("10")));
        var created =
                kitchen.service.create(
                        "Ragú de res",
                        RecipeMode.BATCH,
                        ragu,
                        Set.of(kitchen.lunch),
                        formula(
                                "2500",
                                "150",
                                90,
                                item(beef, "1.2", "kg"),
                                item(tomato, "400", "g")),
                        "ana");

        var cost = kitchen.costing.cost(created.recipe().id(), null);

        assertThat(cost.complete()).isTrue();
        assertThat(cost.lines())
                .extracting(line -> line.cost().toPlainString())
                .containsExactly("14.400000", "1.000000");
        // The tomato loses 20 %: 0.002 ÷ 80 % = 0.0025 per gram used.
        assertThat(cost.lines().get(1).costPerUnit()).isEqualByComparingTo("0.0025");
        assertThat(cost.ingredients()).isEqualByComparingTo("15.4");
        assertThat(cost.labor()).isEqualByComparingTo("4.5");
        assertThat(cost.portions()).isEqualByComparingTo("16.6667");
        assertThat(cost.indirect())
                .extracting(amount -> amount.amount().toPlainString())
                .containsExactly("1.666670", "1.540000");
        assertThat(cost.contingency()).isEqualByComparingTo("1.155334");
        assertThat(cost.total()).isEqualByComparingTo("24.262004");
        assertThat(cost.costPerPortion()).isEqualByComparingTo("1.455717");
        // 1.455717 ÷ 30 % = 4.85239 → never below cost: up to the cent.
        assertThat(cost.minimumPrice()).isEqualByComparingTo("4.86");
    }

    @Test
    void withVatUsesTheCostWithVat() {
        var beef = kitchen.purchased("Carne de res", "0.01", "100");
        kitchen.settings("0", "0", "50", CostBasis.WITH_VAT);
        var created =
                kitchen.service.create(
                        "Lomo",
                        RecipeMode.TO_ORDER,
                        null,
                        Set.of(),
                        formula("200", "200", 0, item(beef, "200", "g")),
                        "ana");

        var cost = kitchen.costing.cost(created.recipe().id(), null);

        assertThat(cost.basis()).isEqualTo(CostBasis.WITH_VAT);
        assertThat(cost.ingredients()).isEqualByComparingTo("2.3");
        assertThat(cost.minimumPrice()).isEqualByComparingTo("4.6");
    }

    @Test
    void aBatchSubRecipeNotYetProducedCostsWhatItsIngredientsAndMinutesCost() {
        var tomato = kitchen.purchased("Tomate", "0.002", "80");
        var sauceItem = kitchen.prepared("Salsa", null);
        kitchen.settings("0.05", "0", "30", CostBasis.WITHOUT_VAT);
        var sauce =
                kitchen.service.create(
                        "Salsa de tomate",
                        RecipeMode.BATCH,
                        sauceItem,
                        Set.of(),
                        formula("1000", "100", 10, item(tomato, "1.2", "kg")),
                        "ana");
        var created = pasta(sauce.recipe().id());

        var cost = kitchen.costing.cost(created.recipe().id(), null);

        var line = cost.lines().getFirst();
        assertThat(line.source()).isEqualTo(RecipeCost.Source.RECIPE);
        // (0.05 × 10 + 1200 g × 0.0025) ÷ 1000 g
        assertThat(line.costPerUnit()).isEqualByComparingTo("0.0035");
        assertThat(line.cost()).isEqualByComparingTo("1.05");
    }

    @Test
    void aBatchSubRecipeAlreadyProducedCostsWhatInventorySays() {
        var tomato = kitchen.purchased("Tomate", "0.002", "80");
        var sauceItem = kitchen.prepared("Salsa", "0.004");
        var sauce =
                kitchen.service.create(
                        "Salsa de tomate",
                        RecipeMode.BATCH,
                        sauceItem,
                        Set.of(),
                        formula("1000", "100", 10, item(tomato, "1200", "g")),
                        "ana");
        var created = pasta(sauce.recipe().id());

        var line = kitchen.costing.cost(created.recipe().id(), null).lines().getFirst();

        assertThat(line.source()).isEqualTo(RecipeCost.Source.INVENTORY);
        assertThat(line.cost()).isEqualByComparingTo("1.2");
    }

    @Test
    void anItemWithoutCostLeavesTheCostIncomplete() {
        var basil = kitchen.purchased("Albahaca", null, "100");
        var tomato = kitchen.purchased("Tomate", "0.002", "100");
        var created =
                kitchen.service.create(
                        "Bruschetta",
                        RecipeMode.TO_ORDER,
                        null,
                        Set.of(),
                        formula("100", "100", 0, item(basil, "5", "g"), item(tomato, "50", "g")),
                        "ana");

        var cost = kitchen.costing.cost(created.recipe().id(), null);

        assertThat(cost.complete()).isFalse();
        assertThat(cost.lines().getFirst().source()).isEqualTo(RecipeCost.Source.MISSING);
        assertThat(cost.lines().getFirst().costPerUnit()).isNull();
        assertThat(cost.ingredients()).isEqualByComparingTo("0.1");
    }

    @Test
    void anOlderVersionKeepsItsOwnCost() {
        var beef = kitchen.purchased("Carne de res", "0.01", "100");
        var created =
                kitchen.service.create(
                        "Lomo",
                        RecipeMode.TO_ORDER,
                        null,
                        Set.of(),
                        formula("200", "200", 0, item(beef, "200", "g")),
                        "ana");
        kitchen.service.newVersion(
                created.recipe().id(), formula("250", "250", 0, item(beef, "250", "g")), "ana");

        assertThat(kitchen.costing.cost(created.recipe().id(), 1).ingredients())
                .isEqualByComparingTo("2");
        assertThat(kitchen.costing.cost(created.recipe().id(), null).ingredients())
                .isEqualByComparingTo("2.5");
    }

    private RecipeDetails pasta(UUID sauceId) {
        return kitchen.service.create(
                "Pasta pomodoro",
                RecipeMode.TO_ORDER,
                null,
                Set.of(),
                formula("300", "300", 0, recipe(sauceId, "300", "g")),
                "ana");
    }
}
