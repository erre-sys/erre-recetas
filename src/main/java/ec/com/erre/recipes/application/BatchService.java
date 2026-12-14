package ec.com.erre.recipes.application;

import ec.com.erre.recipes.domain.Batch;
import ec.com.erre.recipes.domain.BatchNotFoundException;
import ec.com.erre.recipes.domain.BatchStatus;
import ec.com.erre.recipes.domain.Consumption;
import ec.com.erre.recipes.domain.Decimals;
import ec.com.erre.recipes.domain.Ingredient;
import ec.com.erre.recipes.domain.Recipe;
import ec.com.erre.recipes.domain.RecipeFormula;
import ec.com.erre.recipes.domain.RecipeLine;
import ec.com.erre.recipes.domain.RecipeMode;
import ec.com.erre.recipes.domain.RecipeVersion;
import ec.com.erre.recipes.domain.Unit;
import ec.com.erre.recipes.domain.port.BatchRepository;
import ec.com.erre.recipes.domain.port.BatchSearch;
import ec.com.erre.recipes.domain.port.EventPublisher;
import ec.com.erre.recipes.domain.port.IngredientRepository;
import ec.com.erre.recipes.domain.port.RecipeRepository;
import ec.com.erre.recipes.domain.port.ResultPage;
import ec.com.erre.recipes.domain.port.UnitCopyRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Batches (tandas) of BATCH recipes. Registering one works out what it takes from inventory and
 * publishes {@value ProductionEvents#REGISTERED} in the same transaction; inventory produces it or
 * rejects it, and {@link ProductionAnswers} records the answer.
 *
 * <p>What it takes: each line of the current version × (quantity ÷ yield). A TO_ORDER sub-recipe is
 * opened into its own lines; a BATCH sub-recipe is taken as its produced item, already in stock.
 * The same item twice is added up. Quantities keep 3 decimals, rounded up: a batch never takes less
 * than the formula says.
 */
@Service
public class BatchService {

    /**
     * Decimals of the shares (line ÷ yield). Dividing leaves an error in the last of them; with 20,
     * even 10 tonnes times that error stays far below {@link #NOISE_SCALE}.
     */
    static final int FACTOR_SCALE = 20;

    /**
     * The error of the division is cleared at this scale before rounding up to grams, so it never
     * adds a thousandth (100.00000000000000008 is 100, not 100.001).
     */
    static final int NOISE_SCALE = 9;

    /** The note sent to inventory when the batch has none: "Tanda de Ragú de res". */
    static final String DEFAULT_NOTE = "Tanda de ";

    private final BatchRepository batches;
    private final RecipeRepository recipes;
    private final IngredientRepository ingredients;
    private final UnitCopyRepository units;
    private final EventPublisher events;
    private final Clock clock;
    private final Supplier<UUID> ids;

    @Autowired
    public BatchService(
            BatchRepository batches,
            RecipeRepository recipes,
            IngredientRepository ingredients,
            UnitCopyRepository units,
            EventPublisher events,
            Clock clock) {
        this(batches, recipes, ingredients, units, events, clock, UUID::randomUUID);
    }

    /** With fixed ids, for the tests. */
    BatchService(
            BatchRepository batches,
            RecipeRepository recipes,
            IngredientRepository ingredients,
            UnitCopyRepository units,
            EventPublisher events,
            Clock clock,
            Supplier<UUID> ids) {
        this.batches = batches;
        this.recipes = recipes;
        this.ingredients = ingredients;
        this.units = units;
        this.events = events;
        this.clock = clock;
        this.ids = ids;
    }

    @Transactional(readOnly = true)
    public ResultPage<Batch> search(BatchSearch search) {
        return batches.search(search);
    }

    @Transactional(readOnly = true)
    public Batch get(UUID id) {
        return batches.findById(id).orElseThrow(() -> new BatchNotFoundException(id));
    }

    @Transactional
    public Batch register(BatchInput input, String user) {
        var recipe = batchRecipe(input.recipeId());
        var version = currentVersion(recipe);
        var formula = version.formula();
        var quantity = quantity(input, formula);
        checkLot(recipe, input);

        var batch =
                batches.add(
                        new Batch(
                                ids.get(),
                                recipe.id(),
                                version.number(),
                                recipe.name(),
                                recipe.producedItemId(),
                                quantity,
                                BaseUnits.of(formula.yieldDimension()),
                                blankToNull(input.lotCode()),
                                input.expiryDate(),
                                blankToNull(input.note()),
                                consumptions(formula, quantity),
                                BatchStatus.PENDING,
                                null,
                                user,
                                clock.instant()));
        events.publish(ProductionEvents.REGISTERED, 1, registered(batch));
        return batch;
    }

    // --- What is registered -------------------------------------------------------------------

    /** An active BATCH recipe: only those are produced in batches. */
    private Recipe batchRecipe(UUID recipeId) {
        var recipe =
                recipes.findById(recipeId)
                        .orElseThrow(
                                () -> new InvalidFieldException("recipeId", "recipe.notFound"));
        if (!recipe.active()) {
            throw new InvalidFieldException("recipeId", "recipe.inactive");
        }
        if (recipe.mode() != RecipeMode.BATCH) {
            throw new InvalidFieldException("recipeId", "batch.notBatchRecipe");
        }
        return recipe;
    }

    /** What the batch makes, in base units: a unit of the dimension the recipe yields. */
    private BigDecimal quantity(BatchInput input, RecipeFormula formula) {
        var unit =
                ActiveUnits.find(
                        units,
                        input.quantity() == null ? null : input.quantity().unit(),
                        "quantity.unit");
        if (unit.dimension() != formula.yieldDimension()) {
            throw new InvalidFieldException("quantity.unit", "unit.otherDimension");
        }
        var quantity =
                unit.toBase(input.quantity().quantity())
                        .setScale(Unit.QUANTITY_SCALE, RoundingMode.HALF_UP);
        if (quantity.signum() <= 0) {
            throw new InvalidFieldException("quantity.quantity", "quantity.invalid");
        }
        return quantity;
    }

    /** Like inventory: an item with lots needs its expiry; one without lots takes neither. */
    private void checkLot(Recipe recipe, BatchInput input) {
        var produced = ingredient(recipe.producedItemId());
        if (!produced.tracksLots()) {
            if (input.expiryDate() != null) {
                throw new InvalidFieldException("expiryDate", "batch.noLots");
            }
            if (blankToNull(input.lotCode()) != null) {
                throw new InvalidFieldException("lotCode", "batch.noLots");
            }
            return;
        }
        if (input.expiryDate() == null) {
            throw new InvalidFieldException("expiryDate", "field.required");
        }
        if (input.expiryDate().isBefore(LocalDate.now(clock))) {
            throw new InvalidFieldException("expiryDate", "batch.expired");
        }
    }

    // --- What it takes ------------------------------------------------------------------------

    /** What an item or a sub-recipe takes per base unit of what it makes. */
    private record Taken(BigDecimal quantity, String unit) {

        Taken times(BigDecimal factor) {
            return new Taken(quantity.multiply(factor), unit);
        }

        Taken plus(Taken more) {
            return new Taken(quantity.add(more.quantity), unit);
        }
    }

    /** What the batch takes from inventory: what the formula takes per unit × the quantity. */
    private List<Consumption> consumptions(RecipeFormula formula, BigDecimal quantity) {
        var perUnit = takenPerUnit(formula, new HashMap<>(), 1);
        if (perUnit.size() > Batch.CONSUMPTIONS_MAX) {
            throw new InvalidFieldException("recipeId", "batch.tooManyItems");
        }
        return perUnit.entrySet().stream()
                .map(entry -> {
                    var taken = entry.getValue().times(quantity);
                    return new Consumption(
                            entry.getKey(),
                            taken.quantity()
                                    .setScale(NOISE_SCALE, RoundingMode.HALF_UP)
                                    .setScale(Unit.QUANTITY_SCALE, RoundingMode.UP),
                            taken.unit());
                })
                .toList();
    }

    /**
     * What one base unit of the formula takes, by item, in the order of its lines. A TO_ORDER
     * sub-recipe is opened once per batch ({@code opened}), however many lines use it.
     */
    private Map<UUID, Taken> takenPerUnit(
            RecipeFormula formula, Map<UUID, Map<UUID, Taken>> opened, int depth) {
        if (depth > RecipeService.DEPTH_MAX) {
            throw new InvalidFieldException("recipeId", "recipe.cycle");
        }
        var taken = new LinkedHashMap<UUID, Taken>();
        for (var line : formula.lines()) {
            var share =
                    line.quantity()
                            .divide(formula.yieldQuantity(), FACTOR_SCALE, RoundingMode.HALF_UP);
            for (var used : takenByLine(line, opened, depth).entrySet()) {
                taken.merge(used.getKey(), used.getValue().times(share), Taken::plus);
            }
        }
        return taken;
    }

    /** What one base unit of the line takes: an item, the item of a BATCH, or a TO_ORDER opened. */
    private Map<UUID, Taken> takenByLine(
            RecipeLine line, Map<UUID, Map<UUID, Taken>> opened, int depth) {
        if (!line.isRecipe()) {
            var item = ingredient(line.itemId());
            return Map.of(item.itemId(), new Taken(BigDecimal.ONE, BaseUnits.of(item.dimension())));
        }
        var sub =
                recipes.findById(line.recipeId())
                        .orElseThrow(
                                () -> new InvalidFieldException("recipeId", "recipe.notFound"));
        var subFormula = currentVersion(sub).formula();
        if (sub.mode() == RecipeMode.BATCH) {
            return Map.of(
                    sub.producedItemId(),
                    new Taken(BigDecimal.ONE, BaseUnits.of(subFormula.yieldDimension())));
        }
        var known = opened.get(sub.id());
        if (known == null) {
            known = takenPerUnit(subFormula, opened, depth + 1);
            opened.put(sub.id(), known);
        }
        return known;
    }

    private RecipeVersion currentVersion(Recipe recipe) {
        return recipes.findVersion(recipe.id(), recipe.currentVersion())
                .orElseThrow(() -> new InvalidFieldException("recipeId", "version.notFound"));
    }

    private Ingredient ingredient(UUID itemId) {
        return ingredients
                .findById(itemId)
                .orElseThrow(() -> new InvalidFieldException("recipeId", "ingredient.notFound"))
                .ingredient();
    }

    // --- What goes to inventory ---------------------------------------------------------------

    static ProductionEvents.ProductionRegistered registered(Batch batch) {
        return new ProductionEvents.ProductionRegistered(
                batch.id(),
                batch.producedItemId(),
                Decimals.plain(batch.quantity()),
                batch.unit(),
                batch.note() == null ? DEFAULT_NOTE + batch.recipeName() : batch.note(),
                batch.lotCode(),
                batch.expiryDate() == null ? null : batch.expiryDate().toString(),
                batch.consumptions().stream()
                        .map(used ->
                                new ProductionEvents.ProductionRegistered.Used(
                                        used.itemId(),
                                        Decimals.plain(used.quantity()),
                                        used.unit()))
                        .toList());
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
