package ec.com.erre.recipes.application;

import ec.com.erre.recipes.domain.Dimension;
import ec.com.erre.recipes.domain.IngredientKind;
import ec.com.erre.recipes.domain.Recipe;
import ec.com.erre.recipes.domain.RecipeAlreadyExistsException;
import ec.com.erre.recipes.domain.RecipeFormula;
import ec.com.erre.recipes.domain.RecipeLine;
import ec.com.erre.recipes.domain.RecipeMode;
import ec.com.erre.recipes.domain.RecipeNotFoundException;
import ec.com.erre.recipes.domain.RecipeVersion;
import ec.com.erre.recipes.domain.Unit;
import ec.com.erre.recipes.domain.port.IngredientRepository;
import ec.com.erre.recipes.domain.port.MealTimeRepository;
import ec.com.erre.recipes.domain.port.RecipeRepository;
import ec.com.erre.recipes.domain.port.RecipeSearch;
import ec.com.erre.recipes.domain.port.ResultPage;
import ec.com.erre.recipes.domain.port.UnitCopyRepository;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use cases of recipes. Every change of the formula is a new version; the name, meal times and
 * state change the recipe itself. Permissions are checked by the REST adapter.
 *
 * <p>Quantities come in any unit and are stored in base units (g, ml, unit). A line must use a unit
 * of the dimension of what it uses: grams of flour, not millilitres.
 */
@Service
@Transactional(readOnly = true)
public class RecipeService {

    /** A sub-recipe of a sub-recipe of...: deeper than this is a mistake, not a kitchen. */
    static final int DEPTH_MAX = 5;

    /** Where the formula goes in the request that creates a recipe. */
    static final String CREATE_FORMULA = "formula.";

    private final RecipeRepository recipes;
    private final IngredientRepository ingredients;
    private final UnitCopyRepository units;
    private final MealTimeRepository mealTimes;
    private final Clock clock;
    private final Supplier<UUID> ids;
    private final ApplicationEventPublisher changes;

    /**
     * @param changes where each change says which recipe it touched, so {@link RecipeEvents} tells
     *     the other services before the transaction commits
     */
    @Autowired
    public RecipeService(
            RecipeRepository recipes,
            IngredientRepository ingredients,
            UnitCopyRepository units,
            MealTimeRepository mealTimes,
            Clock clock,
            ApplicationEventPublisher changes) {
        this(recipes, ingredients, units, mealTimes, clock, UUID::randomUUID, changes);
    }

    /** Without telling anyone, for the tests of the use cases. */
    public RecipeService(
            RecipeRepository recipes,
            IngredientRepository ingredients,
            UnitCopyRepository units,
            MealTimeRepository mealTimes,
            Clock clock) {
        this(recipes, ingredients, units, mealTimes, clock, UUID::randomUUID, change -> {});
    }

    /** With fixed ids, for the tests. */
    RecipeService(
            RecipeRepository recipes,
            IngredientRepository ingredients,
            UnitCopyRepository units,
            MealTimeRepository mealTimes,
            Clock clock,
            Supplier<UUID> ids,
            ApplicationEventPublisher changes) {
        this.recipes = recipes;
        this.ingredients = ingredients;
        this.units = units;
        this.mealTimes = mealTimes;
        this.clock = clock;
        this.ids = ids;
        this.changes = changes;
    }

    public ResultPage<Recipe> search(RecipeSearch search) {
        return recipes.search(search);
    }

    public Recipe get(UUID id) {
        return recipes.findById(id).orElseThrow(() -> new RecipeNotFoundException(id));
    }

    /** The recipe with its current version, or with {@code version} if it is not null. */
    public RecipeDetails details(UUID id, Integer version) {
        var recipe = get(id);
        int number = version == null ? recipe.currentVersion() : version;
        var found =
                recipes.findVersion(id, number)
                        .orElseThrow(
                                () -> new InvalidFieldException("version", "version.notFound"));
        return describe(recipe, found);
    }

    public List<RecipeVersion> versions(UUID id) {
        get(id);
        return recipes.findVersions(id);
    }

    /**
     * A new recipe with its first version.
     *
     * @param producedItemId the PREPARED item a BATCH recipe makes; null for TO_ORDER
     * @param author who writes it (the user of the token)
     */
    @Transactional
    public RecipeDetails create(
            String name,
            RecipeMode mode,
            UUID producedItemId,
            Set<UUID> mealTimeIds,
            FormulaInput formula,
            String author) {
        var id = ids.get();
        checkName(name, id);
        checkMealTimes(mealTimeIds);
        var producedDimension = producedItem(mode, producedItemId);
        var built = formula(id, formula, producedDimension, CREATE_FORMULA);
        var recipe = new Recipe(id, name, mode, producedItemId, mealTimeIds, author, true, 1, null);
        var first = new RecipeVersion(id, 1, clock.instant(), built, author);
        var added = recipes.add(recipe, first);
        changes.publishEvent(new RecipeEvents.RecipeTouched(id));
        return describe(added, first);
    }

    /** A new version of the formula; the older ones stay as they were. */
    @Transactional
    public RecipeDetails newVersion(UUID id, FormulaInput formula, String author) {
        var recipe = get(id);
        var producedDimension =
                recipe.producedItemId() == null
                        ? null
                        : ingredients
                                .findById(recipe.producedItemId())
                                .map(entry -> entry.ingredient().dimension())
                                .orElse(null);
        var built = formula(id, formula, producedDimension, "");
        var version =
                new RecipeVersion(id, recipe.currentVersion() + 1, clock.instant(), built, author);
        var changed = recipes.addVersion(recipe, version);
        changes.publishEvent(new RecipeEvents.RecipeTouched(id));
        return describe(changed, version);
    }

    /** Only what comes changes; null leaves it as it is. */
    @Transactional
    public Recipe update(UUID id, String name, Set<UUID> mealTimeIds, Boolean active) {
        var recipe = get(id);
        if (name != null) {
            checkName(name, id);
        }
        if (mealTimeIds != null) {
            checkMealTimes(mealTimeIds);
        }
        if (name == null && mealTimeIds == null && active == null) {
            return recipe;
        }
        var updated = recipes.update(recipe.with(name, mealTimeIds, active));
        changes.publishEvent(new RecipeEvents.RecipeTouched(id));
        return updated;
    }

    // --- Checks -------------------------------------------------------------------------------

    private void checkName(String name, UUID exceptId) {
        if (recipes.existsByName(name, exceptId)) {
            throw new RecipeAlreadyExistsException(name);
        }
    }

    private void checkMealTimes(Set<UUID> mealTimeIds) {
        for (var mealTimeId : mealTimeIds) {
            if (mealTimes.findById(mealTimeId).isEmpty()) {
                throw new InvalidFieldException("mealTimeIds", "mealTime.notFound");
            }
        }
    }

    /** The dimension of the item a BATCH recipe makes: it must be a PREPARED item of inventory. */
    private Dimension producedItem(RecipeMode mode, UUID producedItemId) {
        if (mode == RecipeMode.TO_ORDER) {
            if (producedItemId != null) {
                throw new InvalidFieldException("producedItemId", "producedItem.notApplicable");
            }
            return null;
        }
        if (producedItemId == null) {
            throw new InvalidFieldException("producedItemId", "field.required");
        }
        var item =
                ingredients
                        .findById(producedItemId)
                        .orElseThrow(() ->
                                new InvalidFieldException("producedItemId", "ingredient.notFound"))
                        .ingredient();
        if (item.kind() != IngredientKind.PREPARED) {
            throw new InvalidFieldException("producedItemId", "producedItem.notPrepared");
        }
        return item.dimension();
    }

    /**
     * The formula in base units, with every line checked.
     *
     * @param at where the formula is in the request, to name the wrong field: {@value
     *     #CREATE_FORMULA} when creating, empty for a new version
     */
    private RecipeFormula formula(
            UUID recipeId, FormulaInput input, Dimension producedDimension, String at) {
        var yieldUnit = unit(input.yield().unit(), at + "yield.unit");
        if (producedDimension != null && yieldUnit.dimension() != producedDimension) {
            throw new InvalidFieldException(at + "yield.unit", "unit.otherDimension");
        }
        var portionUnit = unit(input.portionSize().unit(), at + "portionSize.unit");
        if (portionUnit.dimension() != yieldUnit.dimension()) {
            throw new InvalidFieldException(at + "portionSize.unit", "unit.otherDimension");
        }
        var yield = yieldUnit.toBase(input.yield().quantity());
        var portion = portionUnit.toBase(input.portionSize().quantity());
        if (yield.signum() <= 0) {
            throw new InvalidFieldException(at + "yield.quantity", "quantity.invalid");
        }
        if (portion.signum() <= 0 || portion.compareTo(yield) > 0) {
            throw new InvalidFieldException(at + "portionSize.quantity", "portion.invalid");
        }
        var lines = new ArrayList<RecipeLine>();
        var seen = new HashSet<UUID>();
        for (int index = 0; index < input.lines().size(); index++) {
            lines.add(line(recipeId, input.lines().get(index), at + "lines[" + index + "]", seen));
        }
        return new RecipeFormula(
                yield, yieldUnit.dimension(), portion, input.minutes(), lines, input.note());
    }

    private RecipeLine line(UUID recipeId, LineInput input, String field, Set<UUID> seen) {
        if ((input.itemId() == null) == (input.recipeId() == null)) {
            throw new InvalidFieldException(field, "line.itemOrRecipe");
        }
        var unit = unit(input.quantity().unit(), field + ".unit");
        var quantity = unit.toBase(input.quantity().quantity());
        if (quantity.signum() <= 0) {
            throw new InvalidFieldException(field + ".quantity", "quantity.invalid");
        }
        Dimension dimension;
        UUID uses;
        if (input.itemId() != null) {
            var item =
                    ingredients
                            .findById(input.itemId())
                            .orElseThrow(() ->
                                    new InvalidFieldException(
                                            field + ".itemId", "ingredient.notFound"))
                            .ingredient();
            if (!item.active()) {
                throw new InvalidFieldException(field + ".itemId", "ingredient.inactive");
            }
            dimension = item.dimension();
            uses = item.itemId();
        } else {
            var sub =
                    recipes.findById(input.recipeId())
                            .orElseThrow(() ->
                                    new InvalidFieldException(
                                            field + ".recipeId", "recipe.notFound"));
            if (!sub.active()) {
                throw new InvalidFieldException(field + ".recipeId", "recipe.inactive");
            }
            if (uses(sub.id(), recipeId)) {
                throw new InvalidFieldException(field + ".recipeId", "recipe.cycle");
            }
            dimension =
                    recipes.findVersion(sub.id(), sub.currentVersion())
                            .orElseThrow()
                            .formula()
                            .yieldDimension();
            uses = sub.id();
        }
        if (unit.dimension() != dimension) {
            throw new InvalidFieldException(field + ".unit", "unit.otherDimension");
        }
        if (!seen.add(uses)) {
            throw new InvalidFieldException(field, "line.repeated");
        }
        return input.itemId() != null
                ? RecipeLine.ofItem(uses, quantity)
                : RecipeLine.ofRecipe(uses, quantity);
    }

    /**
     * Whether {@code recipeId} (its current version) uses {@code target}, directly or through its
     * sub-recipes: a recipe cannot contain itself. Each sub-recipe is looked at once, so a recipe
     * that shares sub-recipes cannot make the check slow; deeper than {@value #DEPTH_MAX} counts as
     * a cycle.
     */
    private boolean uses(UUID recipeId, UUID target) {
        return uses(recipeId, target, 1, new HashSet<>());
    }

    private boolean uses(UUID recipeId, UUID target, int depth, Set<UUID> seen) {
        if (recipeId.equals(target) || depth > DEPTH_MAX) {
            return true;
        }
        if (!seen.add(recipeId)) {
            return false;
        }
        var version = currentVersion(recipeId);
        if (version == null) {
            return false;
        }
        for (var line : version.formula().lines()) {
            if (line.isRecipe() && uses(line.recipeId(), target, depth + 1, seen)) {
                return true;
            }
        }
        return false;
    }

    private RecipeVersion currentVersion(UUID recipeId) {
        return recipes.findById(recipeId)
                .flatMap(recipe -> recipes.findVersion(recipeId, recipe.currentVersion()))
                .orElse(null);
    }

    private Unit unit(String code, String field) {
        return ActiveUnits.find(units, code, field);
    }

    // --- Showing ------------------------------------------------------------------------------

    RecipeDetails describe(Recipe recipe, RecipeVersion version) {
        var lines = new ArrayList<RecipeDetails.Line>();
        for (var line : version.formula().lines()) {
            if (line.isRecipe()) {
                var sub = recipes.findById(line.recipeId());
                var dimension =
                        sub.flatMap(found ->
                                        recipes.findVersion(found.id(), found.currentVersion()))
                                .map(found -> found.formula().yieldDimension())
                                .orElse(version.formula().yieldDimension());
                lines.add(
                        new RecipeDetails.Line(
                                line, sub.map(Recipe::name).orElse("?"), BaseUnits.of(dimension)));
            } else {
                var item = ingredients.findById(line.itemId()).map(entry -> entry.ingredient());
                lines.add(
                        new RecipeDetails.Line(
                                line,
                                item.map(found -> found.name()).orElse("?"),
                                item.map(found -> found.stockUnit())
                                        .orElse(BaseUnits.of(Dimension.MASS))));
            }
        }
        return new RecipeDetails(
                recipe, version, BaseUnits.of(version.formula().yieldDimension()), lines);
    }
}
