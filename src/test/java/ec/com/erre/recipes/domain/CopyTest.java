package ec.com.erre.recipes.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The copies of inventory: what they accept and what they compute. */
class CopyTest {

    private static final Instant NOW = Instant.parse("2026-12-13T15:00:00Z");

    @Test
    void aUnitTurnsAQuantityIntoItsBaseUnit() {
        var kilo =
                new Unit(
                        "kg", "Kilogramo", Dimension.MASS, new BigDecimal("1000"), true, true, NOW);

        assertThat(kilo.toBase(new BigDecimal("1.5"))).isEqualByComparingTo("1500");
        assertThat(kilo.toBase(new BigDecimal("0.0004"))).isEqualByComparingTo("0.4");
    }

    @Test
    void aUnitNeedsAPositiveFactor() {
        assertThatThrownBy(() ->
                        new Unit("kg", "Kilo", Dimension.MASS, BigDecimal.ZERO, true, true, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                        new Unit(" ", "Kilo", Dimension.MASS, BigDecimal.ONE, true, true, NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void anIngredientYieldGoesFromMoreThanZeroToOneHundred() {
        assertThatThrownBy(() -> ingredient("0")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ingredient("100.5")).isInstanceOf(IllegalArgumentException.class);
        assertThat(ingredient("80").yieldPercent()).isEqualByComparingTo("80");
    }

    @Test
    void theCostOfTheBusinessIsWithOrWithoutVat() {
        var cost =
                new IngredientCost(
                        UUID.randomUUID(),
                        new BigDecimal("0.0012"),
                        new BigDecimal("0.001344"),
                        null,
                        null,
                        NOW);

        assertThat(cost.average(CostBasis.WITHOUT_VAT)).isEqualByComparingTo("0.0012");
        assertThat(cost.average(CostBasis.WITH_VAT)).isEqualByComparingTo("0.001344");
        assertThatThrownBy(() ->
                        new IngredientCost(
                                UUID.randomUUID(),
                                new BigDecimal("-1"),
                                BigDecimal.ONE,
                                null,
                                null,
                                NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aMealTimeChangesOnlyWhatComes() {
        var lunch = new MealTime(UUID.randomUUID(), "Almuerzo", 1, true, null);

        assertThat(lunch.with(null, 5, null))
                .isEqualTo(new MealTime(lunch.id(), "Almuerzo", 5, true, null));
        assertThat(lunch.with("Comida", null, false).name()).isEqualTo("Comida");
        assertThatThrownBy(() -> new MealTime(lunch.id(), "x".repeat(41), 0, true, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MealTime(lunch.id(), "Cena", -1, true, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Ingredient ingredient(String yield) {
        return new Ingredient(
                UUID.randomUUID(),
                "Cebolla",
                IngredientKind.PURCHASED,
                UUID.randomUUID(),
                "g",
                Dimension.MASS,
                null,
                new BigDecimal(yield),
                null,
                false,
                true,
                NOW);
    }
}
