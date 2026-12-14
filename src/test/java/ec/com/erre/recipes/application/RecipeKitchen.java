package ec.com.erre.recipes.application;

import ec.com.erre.recipes.domain.CostBasis;
import ec.com.erre.recipes.domain.CostSettings;
import ec.com.erre.recipes.domain.Dimension;
import ec.com.erre.recipes.domain.IndirectCost;
import ec.com.erre.recipes.domain.Ingredient;
import ec.com.erre.recipes.domain.IngredientCost;
import ec.com.erre.recipes.domain.IngredientKind;
import ec.com.erre.recipes.domain.MealTime;
import ec.com.erre.recipes.domain.Unit;
import ec.com.erre.recipes.domain.port.CostSettingsRepository;
import ec.com.erre.recipes.domain.port.MealTimeRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * A small kitchen for the tests of recipes: the units, a few ingredients with costs, the cost
 * settings and the services, all in memory.
 */
final class RecipeKitchen {

    static final Instant NOW = Instant.parse("2026-12-14T03:00:00Z");

    final InMemoryCopy.Units units = new InMemoryCopy.Units();
    final InMemoryCopy.Ingredients ingredients = new InMemoryCopy.Ingredients();
    final InMemoryRecipes recipes = new InMemoryRecipes();
    final Settings settings = new Settings();
    final MealTimes mealTimes = new MealTimes();
    final RecipeService service =
            new RecipeService(
                    recipes, ingredients, units, mealTimes, Clock.fixed(NOW, ZoneOffset.UTC));
    final RecipeCostingService costing =
            new RecipeCostingService(
                    service, recipes, ingredients, new CostSettingsService(settings));

    final UUID lunch = UUID.randomUUID();

    RecipeKitchen() {
        for (var unit :
                List.of(
                        new Unit("g", "Gramo", Dimension.MASS, BigDecimal.ONE, true, true, NOW),
                        new Unit(
                                "kg",
                                "Kilogramo",
                                Dimension.MASS,
                                new BigDecimal("1000"),
                                true,
                                true,
                                NOW),
                        new Unit(
                                "ml",
                                "Mililitro",
                                Dimension.VOLUME,
                                BigDecimal.ONE,
                                true,
                                true,
                                NOW),
                        new Unit(
                                "l",
                                "Litro",
                                Dimension.VOLUME,
                                new BigDecimal("1000"),
                                true,
                                true,
                                NOW),
                        new Unit(
                                "unit",
                                "Unidad",
                                Dimension.COUNT,
                                BigDecimal.ONE,
                                true,
                                true,
                                NOW))) {
            units.save(unit);
        }
        mealTimes.save(new MealTime(lunch, "Almuerzo", 1, true, null));
    }

    /** An ingredient bought as it is, in grams, with its cost per gram and its yield. */
    UUID purchased(String name, String costPerGram, String yieldPercent) {
        return item(name, IngredientKind.PURCHASED, Dimension.MASS, "g", costPerGram, yieldPercent);
    }

    /** A PREPARED item (what a BATCH recipe makes); null cost until it is produced. */
    UUID prepared(String name, String costPerGram) {
        return item(name, IngredientKind.PREPARED, Dimension.MASS, "g", costPerGram, "100");
    }

    UUID item(
            String name,
            IngredientKind kind,
            Dimension dimension,
            String unit,
            String cost,
            String yieldPercent) {
        var id = UUID.randomUUID();
        ingredients.save(
                new Ingredient(
                        id,
                        name,
                        kind,
                        null,
                        unit,
                        dimension,
                        null,
                        new BigDecimal(yieldPercent),
                        kind == IngredientKind.PREPARED ? new BigDecimal("150") : null,
                        false,
                        true,
                        NOW));
        if (cost != null) {
            var value = new BigDecimal(cost);
            ingredients.saveCost(
                    new IngredientCost(
                            id, value, value.multiply(new BigDecimal("1.15")), null, null, NOW));
        }
        return id;
    }

    void settings(
            String perMinute,
            String contingency,
            String target,
            CostBasis basis,
            IndirectCost... indirect) {
        settings.stored =
                new CostSettings(
                        new BigDecimal(perMinute),
                        new BigDecimal(contingency),
                        new BigDecimal(target),
                        basis,
                        List.of(indirect),
                        null);
    }

    static QuantityInput q(String quantity, String unit) {
        return new QuantityInput(new BigDecimal(quantity), unit);
    }

    static LineInput item(UUID itemId, String quantity, String unit) {
        return new LineInput(itemId, null, q(quantity, unit));
    }

    static LineInput recipe(UUID recipeId, String quantity, String unit) {
        return new LineInput(null, recipeId, q(quantity, unit));
    }

    static FormulaInput formula(
            String yieldGrams, String portionGrams, int minutes, LineInput... lines) {
        return new FormulaInput(
                q(yieldGrams, "g"), q(portionGrams, "g"), minutes, List.of(lines), null);
    }

    static final class Settings implements CostSettingsRepository {
        CostSettings stored;

        @Override
        public Optional<CostSettings> find() {
            return Optional.ofNullable(stored);
        }

        @Override
        public CostSettings save(CostSettings settings) {
            stored = settings;
            return settings;
        }
    }

    static final class MealTimes implements MealTimeRepository {
        final List<MealTime> stored = new ArrayList<>();

        @Override
        public List<MealTime> findAll(boolean includeInactive) {
            return List.copyOf(stored);
        }

        @Override
        public Optional<MealTime> findById(UUID id) {
            return stored.stream().filter(mealTime -> mealTime.id().equals(id)).findFirst();
        }

        @Override
        public boolean existsByName(String name, UUID exceptId) {
            return false;
        }

        @Override
        public MealTime save(MealTime mealTime) {
            stored.add(mealTime);
            return mealTime;
        }
    }
}
