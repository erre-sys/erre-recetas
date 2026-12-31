package ec.com.erre.recipes.application;

import ec.com.erre.recipes.domain.Decimals;
import ec.com.erre.recipes.domain.MealTime;
import ec.com.erre.recipes.domain.port.EventPublisher;
import ec.com.erre.recipes.domain.port.MealTimeRepository;
import ec.com.erre.recipes.domain.port.RecipeRepository;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Tells the other services how a recipe is now ({@value #RECIPE_CHANGED}): its current version, its
 * "aplica para" and its cost. erre-catalogo keeps a copy to know what a dish is made with, whether
 * it can be available and its minimum price.
 *
 * <p>The use cases only say what they touched (a recipe, an item, everything); the event is
 * recorded right before their transaction commits, with the cost as it is then, in the same
 * transaction as the change.
 */
@Component
public class RecipeEvents {

    public static final String RECIPE_CHANGED = "recipes.recipe.changed";

    /** A recipe, its version or its "aplica para" changed. */
    public record RecipeTouched(UUID recipeId) {}

    /** The copy of an item of inventory or its cost changed: the recipes that use it, too. */
    public record ItemTouched(UUID itemId) {}

    /** The cost settings or the meal times changed: every recipe. */
    public record AllTouched() {}

    /** Data of {@value #RECIPE_CHANGED}, version 1. Amounts as text. */
    public record RecipeChanged(
            UUID recipeId,
            String name,
            String mode,
            UUID producedItemId,
            Portion portion,
            List<MealTimeData> mealTimes,
            String costPerPortion,
            String minimumPrice,
            boolean costComplete,
            boolean active) {

        /** One portion, in the base unit (g, ml or unit). */
        public record Portion(String quantity, String unit) {}

        public record MealTimeData(UUID id, String name) {}
    }

    private final RecipeCostingService costing;
    private final RecipeRepository recipes;
    private final MealTimeRepository mealTimes;
    private final EventPublisher events;

    public RecipeEvents(
            RecipeCostingService costing,
            RecipeRepository recipes,
            MealTimeRepository mealTimes,
            EventPublisher events) {
        this.costing = costing;
        this.recipes = recipes;
        this.mealTimes = mealTimes;
        this.events = events;
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void on(RecipeTouched touched) {
        announce(touched.recipeId());
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void on(ItemTouched touched) {
        recipes.findIdsUsingItem(touched.itemId()).forEach(this::announce);
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void on(AllTouched touched) {
        announceAll();
    }

    /** Every recipe, active or not: the initial load of the services that keep a copy. */
    @Transactional
    public int announceAll() {
        var ids = recipes.findAllIds();
        ids.forEach(this::announce);
        return ids.size();
    }

    private void announce(UUID recipeId) {
        var cost = costing.cost(recipeId, null);
        var details = cost.recipe();
        var recipe = details.recipe();
        var names =
                mealTimes.findAll(true).stream()
                        .filter(mealTime -> recipe.mealTimeIds().contains(mealTime.id()))
                        .sorted(Comparator.comparingInt(MealTime::position))
                        .map(mealTime ->
                                new RecipeChanged.MealTimeData(mealTime.id(), mealTime.name()))
                        .toList();
        events.publish(
                RECIPE_CHANGED,
                1,
                new RecipeChanged(
                        recipe.id(),
                        recipe.name(),
                        recipe.mode().name(),
                        recipe.producedItemId(),
                        new RecipeChanged.Portion(
                                Decimals.plain(details.version().formula().portionSize()),
                                details.yieldUnit()),
                        names,
                        Decimals.plain(cost.costPerPortion()),
                        Decimals.plain(cost.minimumPrice()),
                        cost.complete(),
                        recipe.active()));
    }
}
