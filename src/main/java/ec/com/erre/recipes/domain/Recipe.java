package ec.com.erre.recipes.domain;

import java.util.Set;
import java.util.UUID;

/**
 * A recipe of the business. What it says lives in its versions ({@link RecipeVersion}): every
 * change of the formula is a new version, so the history of costs and which version each batch used
 * are kept. The name, meal times and state change here, without a new version.
 *
 * @param producedItemId for a BATCH recipe, the PREPARED item of inventory it makes; null for
 *     TO_ORDER
 * @param author who wrote it (username); kept from now on for the advisors of a later version
 * @param currentVersion the number of its newest version, 1 or more
 */
public record Recipe(
        UUID id,
        String name,
        RecipeMode mode,
        UUID producedItemId,
        Set<UUID> mealTimeIds,
        String author,
        boolean active,
        int currentVersion,
        Audit audit) {

    public static final int NAME_MAX = 80;

    /** "Aplica para": a recipe is for a few moments of the day, not for dozens. */
    public static final int MEAL_TIMES_MAX = 10;

    public Recipe {
        if (id == null || mode == null) {
            throw new IllegalArgumentException("Recipe id and mode are required");
        }
        if (name == null || name.isBlank() || name.length() > NAME_MAX) {
            throw new IllegalArgumentException(
                    "Recipe name must have 1 to " + NAME_MAX + " characters");
        }
        if ((mode == RecipeMode.BATCH) != (producedItemId != null)) {
            throw new IllegalArgumentException("A BATCH recipe makes an item; TO_ORDER does not");
        }
        if (author == null || author.isBlank() || currentVersion < 1) {
            throw new IllegalArgumentException("Author is required and versions start at 1");
        }
        mealTimeIds = mealTimeIds == null ? Set.of() : Set.copyOf(mealTimeIds);
    }

    public Recipe with(String newName, Set<UUID> newMealTimes, Boolean newActive) {
        return new Recipe(
                id,
                newName == null ? name : newName,
                mode,
                producedItemId,
                newMealTimes == null ? mealTimeIds : newMealTimes,
                author,
                newActive == null ? active : newActive,
                currentVersion,
                audit);
    }

    public Recipe withVersion(int number) {
        return new Recipe(
                id, name, mode, producedItemId, mealTimeIds, author, active, number, audit);
    }
}
