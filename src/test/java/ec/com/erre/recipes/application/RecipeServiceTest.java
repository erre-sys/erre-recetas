package ec.com.erre.recipes.application;

import static ec.com.erre.recipes.application.RecipeKitchen.formula;
import static ec.com.erre.recipes.application.RecipeKitchen.item;
import static ec.com.erre.recipes.application.RecipeKitchen.q;
import static ec.com.erre.recipes.application.RecipeKitchen.recipe;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.com.erre.recipes.domain.Dimension;
import ec.com.erre.recipes.domain.IngredientKind;
import ec.com.erre.recipes.domain.RecipeAlreadyExistsException;
import ec.com.erre.recipes.domain.RecipeMode;
import ec.com.erre.recipes.domain.RecipeNotFoundException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class RecipeServiceTest {

    private final RecipeKitchen kitchen = new RecipeKitchen();
    private final RecipeService service = kitchen.service;
    private final UUID flour = kitchen.purchased("Harina", "0.001", "100");
    private final UUID oil =
            kitchen.item("Aceite", IngredientKind.PURCHASED, Dimension.VOLUME, "ml", "0.01", "100");
    private final UUID dough = kitchen.prepared("Masa de focaccia", null);

    @Test
    void storesTheFormulaInBaseUnitsAndDescribesIt() {
        var created =
                service.create(
                        "Masa de focaccia",
                        RecipeMode.BATCH,
                        dough,
                        Set.of(kitchen.lunch),
                        new FormulaInput(
                                q("2", "kg"),
                                q("0.25", "kg"),
                                30,
                                List.of(item(flour, "1.5", "kg"), item(oil, "0.1", "l")),
                                null),
                        "ana");

        assertThat(created.recipe().currentVersion()).isEqualTo(1);
        assertThat(created.recipe().author()).isEqualTo("ana");
        assertThat(created.version().validFrom()).isEqualTo(RecipeKitchen.NOW);
        assertThat(created.yieldUnit()).isEqualTo("g");
        assertThat(created.version().formula().yieldQuantity()).isEqualByComparingTo("2000");
        assertThat(created.version().formula().portions()).isEqualByComparingTo("8");
        assertThat(created.lines())
                .extracting(line ->
                        line.name()
                                + " "
                                + line.line().quantity().stripTrailingZeros().toPlainString()
                                + " "
                                + line.unit())
                .containsExactly("Harina 1500 g", "Aceite 100 ml");
    }

    @Test
    void aNewVersionKeepsTheOldOne() {
        var created = toOrder("Pan", item(flour, "100", "g"));
        service.newVersion(
                created.recipe().id(), formula("120", "120", 0, item(flour, "120", "g")), "luis");

        var versions = service.versions(created.recipe().id());

        assertThat(versions).extracting(version -> version.number()).containsExactly(2, 1);
        assertThat(service.get(created.recipe().id()).currentVersion()).isEqualTo(2);
        assertThat(service.details(created.recipe().id(), 1).version().createdBy())
                .isEqualTo("ana");
        assertRejected(() -> service.details(created.recipe().id(), 3), "version.notFound");
    }

    @Test
    void theNameIsUniqueIgnoringCase() {
        toOrder("Pan", item(flour, "100", "g"));

        assertThatThrownBy(() -> toOrder(" pan ", item(flour, "100", "g")))
                .isInstanceOf(RecipeAlreadyExistsException.class);
    }

    @Test
    void updateChangesOnlyWhatComes() {
        var created = toOrder("Pan", item(flour, "100", "g"));

        var changed = service.update(created.recipe().id(), null, null, false);

        assertThat(changed.name()).isEqualTo("Pan");
        assertThat(changed.active()).isFalse();
        assertThatThrownBy(() -> service.update(UUID.randomUUID(), "x", null, null))
                .isInstanceOf(RecipeNotFoundException.class);
        assertRejected(
                () -> service.update(created.recipe().id(), null, Set.of(UUID.randomUUID()), null),
                "mealTime.notFound");
    }

    @Test
    void aBatchRecipeMakesAPreparedItem() {
        assertRejected(
                () ->
                        service.create(
                                "Masa",
                                RecipeMode.BATCH,
                                null,
                                Set.of(),
                                formula("100", "100", 0, item(flour, "100", "g")),
                                "ana"),
                "field.required");
        assertRejected(
                () ->
                        service.create(
                                "Masa",
                                RecipeMode.BATCH,
                                flour,
                                Set.of(),
                                formula("100", "100", 0, item(flour, "100", "g")),
                                "ana"),
                "producedItem.notPrepared");
        assertRejected(
                () ->
                        service.create(
                                "Masa",
                                RecipeMode.TO_ORDER,
                                dough,
                                Set.of(),
                                formula("100", "100", 0, item(flour, "100", "g")),
                                "ana"),
                "producedItem.notApplicable");
    }

    @Test
    void quantitiesMatchWhatTheyMeasure() {
        assertRejected(() -> toOrder("Pan", item(flour, "100", "ml")), "unit.otherDimension");
        assertRejected(() -> toOrder("Pan", item(flour, "0", "g")), "quantity.invalid");
        assertRejected(() -> toOrder("Pan", item(flour, "100", "taza")), "unit.notFound");
        assertRejected(
                () ->
                        service.create(
                                "Pan",
                                RecipeMode.TO_ORDER,
                                null,
                                Set.of(),
                                formula("100", "150", 0, item(flour, "100", "g")),
                                "ana"),
                "portion.invalid");
    }

    @Test
    void eachLineIsAnItemOrARecipeAndDoesNotRepeat() {
        assertRejected(
                () -> toOrder("Pan", new LineInput(null, null, q("1", "g"))), "line.itemOrRecipe");
        assertRejected(
                () -> toOrder("Pan", item(UUID.randomUUID(), "1", "g")), "ingredient.notFound");
        assertRejected(
                () -> toOrder("Pan", item(flour, "1", "g"), item(flour, "2", "g")),
                "line.repeated");
    }

    @Test
    void aRecipeCannotContainItself() {
        var sauce = toOrder("Salsa", item(flour, "10", "g"));
        var pasta = toOrder("Pasta", recipe(sauce.recipe().id(), "100", "g"));

        assertRejected(
                () ->
                        service.newVersion(
                                sauce.recipe().id(),
                                formula("100", "100", 0, recipe(pasta.recipe().id(), "50", "g")),
                                "ana"),
                "recipe.cycle");
        assertRejected(
                () ->
                        service.newVersion(
                                sauce.recipe().id(),
                                formula("100", "100", 0, recipe(sauce.recipe().id(), "50", "g")),
                                "ana"),
                "recipe.cycle");
    }

    @Test
    void anInactiveSubRecipeCannotBeUsed() {
        var sauce = toOrder("Salsa", item(flour, "10", "g"));
        service.update(sauce.recipe().id(), null, null, false);

        assertRejected(
                () -> toOrder("Pasta", recipe(sauce.recipe().id(), "100", "g")), "recipe.inactive");
    }

    private RecipeDetails toOrder(String name, LineInput... lines) {
        return service.create(
                name, RecipeMode.TO_ORDER, null, Set.of(), formula("100", "100", 0, lines), "ana");
    }

    private static void assertRejected(ThrowingCallable call, String messageKey) {
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(
                        InvalidFieldException.class,
                        ex -> assertThat(ex.messageKey()).isEqualTo(messageKey));
    }
}
