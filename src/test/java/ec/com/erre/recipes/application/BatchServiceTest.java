package ec.com.erre.recipes.application;

import static ec.com.erre.recipes.application.RecipeKitchen.formula;
import static ec.com.erre.recipes.application.RecipeKitchen.item;
import static ec.com.erre.recipes.application.RecipeKitchen.q;
import static ec.com.erre.recipes.application.RecipeKitchen.recipe;
import static ec.com.erre.recipes.application.Rejections.assertRejected;
import static org.assertj.core.api.Assertions.assertThat;

import ec.com.erre.recipes.application.ProductionEvents.ProductionApplied;
import ec.com.erre.recipes.application.ProductionEvents.ProductionRegistered;
import ec.com.erre.recipes.application.ProductionEvents.ProductionRejected;
import ec.com.erre.recipes.domain.BatchStatus;
import ec.com.erre.recipes.domain.Dimension;
import ec.com.erre.recipes.domain.Ingredient;
import ec.com.erre.recipes.domain.IngredientKind;
import ec.com.erre.recipes.domain.RecipeMode;
import ec.com.erre.recipes.domain.port.ReceivedEvent;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BatchServiceTest {

    private static final AlertRules RULES =
            new AlertRules(Duration.ofDays(7), Duration.ofMinutes(10));

    private final RecipeKitchen kitchen = new RecipeKitchen();
    private final InMemoryBatches batches = new InMemoryBatches();
    private final RecordingEventPublisher events = new RecordingEventPublisher();
    private final BatchService service =
            new BatchService(
                    batches,
                    kitchen.recipes,
                    kitchen.ingredients,
                    kitchen.units,
                    events,
                    Clock.fixed(RecipeKitchen.NOW, ZoneOffset.UTC));

    private final UUID flour = kitchen.purchased("Harina", "0.001", "100");
    private final UUID water =
            kitchen.item("Agua", IngredientKind.PURCHASED, Dimension.VOLUME, "ml", "0", "100");
    private final UUID salt = kitchen.purchased("Sal", "0.0005", "100");
    private final UUID dough = kitchen.prepared("Masa de focaccia", null);

    /** Masa: 1 kg of dough from 600 g flour, 400 ml water and 7 g salt. */
    private UUID doughRecipe() {
        return kitchen.service
                .create(
                        "Masa de focaccia",
                        RecipeMode.BATCH,
                        dough,
                        Set.of(),
                        formula(
                                "1000",
                                "100",
                                20,
                                item(flour, "600", "g"),
                                item(water, "400", "ml"),
                                item(salt, "7", "g")),
                        "ana")
                .recipe()
                .id();
    }

    private BatchInput input(UUID recipeId, String quantity, String unit) {
        return new BatchInput(recipeId, q(quantity, unit), null, null, null);
    }

    @Test
    void takesEachLineTimesQuantityOverYieldAndPublishesIt() {
        var recipeId = doughRecipe();

        var batch = service.register(input(recipeId, "2.5", "kg"), "ana");

        assertThat(batch.status()).isEqualTo(BatchStatus.PENDING);
        assertThat(batch.quantity()).isEqualByComparingTo("2500");
        assertThat(batch.unit()).isEqualTo("g");
        assertThat(batch.recipeVersion()).isEqualTo(1);
        assertThat(batch.consumptions())
                .extracting(used -> used.quantity().toPlainString() + " " + used.unit())
                .containsExactly("1500.000 g", "1000.000 ml", "17.500 g");

        var published = events.published();
        assertThat(published).hasSize(1);
        assertThat(published.getFirst().type()).isEqualTo("recipes.production.registered");
        var data = (ProductionRegistered) published.getFirst().data();
        assertThat(data.batchId()).isEqualTo(batch.id());
        assertThat(data.itemId()).isEqualTo(dough);
        assertThat(data.quantity()).isEqualTo("2500");
        assertThat(data.note()).isEqualTo("Tanda de Masa de focaccia");
        assertThat(data.consumptions())
                .extracting(ProductionRegistered.Used::quantity)
                .containsExactly("1500", "1000", "17.5");
    }

    @Test
    void roundsUpSoABatchNeverTakesLessThanTheFormula() {
        var recipeId = doughRecipe();

        var batch = service.register(input(recipeId, "333", "g"), "ana");

        // 7 g × 0.333 = 2.331 exactly; 600 × 0.333 = 199.8; 400 × 0.333 = 133.2
        assertThat(batch.consumptions())
                .extracting(used -> used.quantity().toPlainString())
                .containsExactly("199.800", "133.200", "2.331");
        var third = service.register(input(recipeId, "1", "g"), "ana");
        // 7 g × 0.001 = 0.007; 600 × 0.001 = 0.6
        assertThat(third.consumptions().get(2).quantity()).isEqualByComparingTo("0.007");
    }

    @Test
    void opensToOrderSubRecipesAndTakesBatchSubRecipesAsTheirItem() {
        var doughId = doughRecipe();
        var oil =
                kitchen.item(
                        "Aceite", IngredientKind.PURCHASED, Dimension.VOLUME, "ml", "0.01", "100");
        var topping =
                kitchen.service
                        .create(
                                "Cobertura",
                                RecipeMode.TO_ORDER,
                                null,
                                Set.of(),
                                formula(
                                        "100",
                                        "100",
                                        0,
                                        item(salt, "10", "g"),
                                        item(flour, "90", "g")),
                                "ana")
                        .recipe()
                        .id();
        var focaccia = kitchen.prepared("Focaccia", null);
        var recipeId =
                kitchen.service
                        .create(
                                "Focaccia",
                                RecipeMode.BATCH,
                                focaccia,
                                Set.of(),
                                new FormulaInput(
                                        q("1200", "g"),
                                        q("150", "g"),
                                        30,
                                        List.of(
                                                recipe(doughId, "1", "kg"),
                                                recipe(topping, "200", "g"),
                                                new LineInput(oil, null, q("50", "ml"))),
                                        null),
                                "ana")
                        .recipe()
                        .id();

        var batch = service.register(input(recipeId, "2400", "g"), "ana");

        // ×2: the dough (BATCH) as its item, the topping opened (salt 40 g, flour 360 g), oil
        assertThat(batch.consumptions())
                .extracting(used -> used.itemId())
                .containsExactly(dough, salt, flour, oil);
        assertThat(batch.consumptions())
                .extracting(used -> used.quantity().toPlainString())
                .containsExactly("2000.000", "40.000", "360.000", "100.000");
    }

    @Test
    void theSameItemTwiceIsAddedUp() {
        var topping =
                kitchen.service
                        .create(
                                "Cobertura",
                                RecipeMode.TO_ORDER,
                                null,
                                Set.of(),
                                formula("100", "100", 0, item(salt, "100", "g")),
                                "ana")
                        .recipe()
                        .id();
        var recipeId =
                kitchen.service
                        .create(
                                "Masa salada",
                                RecipeMode.BATCH,
                                dough,
                                Set.of(),
                                formula(
                                        "1000",
                                        "100",
                                        0,
                                        item(salt, "10", "g"),
                                        recipe(topping, "5", "g")),
                                "ana")
                        .recipe()
                        .id();

        var batch = service.register(input(recipeId, "1000", "g"), "ana");

        assertThat(batch.consumptions()).hasSize(1);
        assertThat(batch.consumptions().getFirst().quantity()).isEqualByComparingTo("15");
    }

    @Test
    void onlyAnActiveBatchRecipeInItsDimension() {
        var recipeId = doughRecipe();
        var toOrder =
                kitchen.service
                        .create(
                                "Pan",
                                RecipeMode.TO_ORDER,
                                null,
                                Set.of(),
                                formula("100", "100", 0, item(flour, "100", "g")),
                                "ana")
                        .recipe()
                        .id();

        assertRejected(
                () -> service.register(input(toOrder, "1", "kg"), "ana"), "batch.notBatchRecipe");
        assertRejected(
                () -> service.register(input(UUID.randomUUID(), "1", "kg"), "ana"),
                "recipe.notFound");
        assertRejected(
                () -> service.register(input(recipeId, "1", "l"), "ana"), "unit.otherDimension");
        assertRejected(
                () -> service.register(input(recipeId, "0", "g"), "ana"), "quantity.invalid");
        kitchen.service.update(recipeId, null, null, false);
        assertRejected(
                () -> service.register(input(recipeId, "1", "kg"), "ana"), "recipe.inactive");
        assertThat(events.published()).isEmpty();
    }

    @Test
    void lotsLikeInventory() {
        var recipeId = doughRecipe();
        var noLots = new BatchInput(recipeId, q("1", "kg"), "L-1", null, null);
        assertRejected(() -> service.register(noLots, "ana"), "batch.noLots");

        var withLots = UUID.randomUUID();
        kitchen.ingredients.save(
                new Ingredient(
                        withLots,
                        "Ragú",
                        IngredientKind.PREPARED,
                        null,
                        "g",
                        Dimension.MASS,
                        null,
                        new BigDecimal("100"),
                        null,
                        true,
                        true,
                        RecipeKitchen.NOW));
        var ragu =
                kitchen.service
                        .create(
                                "Ragú",
                                RecipeMode.BATCH,
                                withLots,
                                Set.of(),
                                formula("1000", "100", 0, item(flour, "100", "g")),
                                "ana")
                        .recipe()
                        .id();
        assertRejected(() -> service.register(input(ragu, "1", "kg"), "ana"), "field.required");
        var today = LocalDate.of(2026, 12, 14);
        assertRejected(
                () ->
                        service.register(
                                new BatchInput(ragu, q("1", "kg"), null, today.minusDays(1), null),
                                "ana"),
                "batch.expired");

        var batch =
                service.register(
                        new BatchInput(
                                ragu, q("1", "kg"), " R-14 ", today.plusDays(5), "Para el finde"),
                        "ana");

        var data = (ProductionRegistered) events.published().getFirst().data();
        assertThat(data.lotCode()).isEqualTo("R-14");
        assertThat(data.expiryDate()).isEqualTo("2026-12-19");
        assertThat(data.note()).isEqualTo("Para el finde");
        assertThat(batch.lotCode()).isEqualTo("R-14");
    }

    @Test
    void inventoryAnswersOnceAndTheAnswerStays() {
        var batch = service.register(input(doughRecipe(), "1", "kg"), "ana");
        var applied = new ProductionAnswers.Applied(batches);
        var rejected = new ProductionAnswers.Rejected(batches);
        var productionId = UUID.randomUUID();

        applied.handle(
                new ReceivedEvent<>(
                        UUID.randomUUID(),
                        RecipeKitchen.NOW,
                        new ProductionApplied(
                                batch.id(), productionId, 12, "1000", "g", "0.00071", "0.0008")));
        rejected.handle(
                new ReceivedEvent<>(
                        UUID.randomUUID(),
                        RecipeKitchen.NOW,
                        new ProductionRejected(
                                batch.id(), "INVALID_BATCH", "No.", null, null, null, null, null)));
        applied.handle(
                new ReceivedEvent<>(
                        UUID.randomUUID(),
                        RecipeKitchen.NOW,
                        new ProductionApplied(
                                UUID.randomUUID(), productionId, 13, "1", "g", "1", "1")));

        var stored = batches.findById(batch.id()).orElseThrow();
        assertThat(stored.status()).isEqualTo(BatchStatus.APPLIED);
        assertThat(stored.result().productionNumber()).isEqualTo(12L);
        assertThat(stored.result().unitCost()).isEqualByComparingTo("0.00071");
        assertThat(stored.result().rejectionCode()).isNull();
    }

    @Test
    void aRejectedBatchKeepsItsReasonAndRaisesAnAlert() {
        var recipeId = doughRecipe();
        var batch = service.register(input(recipeId, "1", "kg"), "ana");
        new ProductionAnswers.Rejected(batches)
                .handle(
                        new ReceivedEvent<>(
                                UUID.randomUUID(),
                                RecipeKitchen.NOW,
                                new ProductionRejected(
                                        batch.id(),
                                        "INSUFFICIENT_STOCK",
                                        "No alcanza Harina: hay 100 g y la tanda necesita 600 g.",
                                        flour,
                                        null,
                                        "100",
                                        "600",
                                        "g")));
        service.register(input(recipeId, "1", "kg"), "ana");

        var stored = batches.findById(batch.id()).orElseThrow();
        assertThat(stored.status()).isEqualTo(BatchStatus.REJECTED);
        assertThat(stored.result().rejectionDetail()).startsWith("No alcanza Harina");

        var later = Clock.fixed(RecipeKitchen.NOW.plus(Duration.ofMinutes(11)), ZoneOffset.UTC);
        var alerts = new AlertService(batches, later, RULES).alerts();
        assertThat(alerts)
                .extracting(Alert::kind)
                .containsExactly(Alert.Kind.BATCH_REJECTED, Alert.Kind.BATCH_PENDING);
        assertThat(alerts.getFirst().names()).containsExactly("Masa de focaccia");
        var aMinuteLater = Clock.fixed(RecipeKitchen.NOW.plusSeconds(60), ZoneOffset.UTC);
        assertThat(new AlertService(batches, aMinuteLater, RULES).alerts())
                .extracting(Alert::kind)
                .containsExactly(Alert.Kind.BATCH_REJECTED);
    }
}
