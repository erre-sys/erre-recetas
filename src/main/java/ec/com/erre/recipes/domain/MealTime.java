package ec.com.erre.recipes.domain;

import java.util.UUID;

/**
 * When a recipe is served ("aplica para"): breakfast, lunch, dinner, something to snack on... The
 * business keeps the list, so a menu changes without touching the web. Never deleted: inactivated.
 *
 * @param position order in lists, lower first
 */
public record MealTime(UUID id, String name, int position, boolean active, Audit audit) {

    public static final int NAME_MAX = 40;

    public MealTime {
        if (id == null) {
            throw new IllegalArgumentException("Meal time id is required");
        }
        if (name == null || name.isBlank() || name.length() > NAME_MAX) {
            throw new IllegalArgumentException("Meal time name must have 1 to 40 characters");
        }
        if (position < 0) {
            throw new IllegalArgumentException("Position is 0 or more");
        }
    }

    public MealTime with(String newName, Integer newPosition, Boolean newActive) {
        return new MealTime(
                id,
                newName == null ? name : newName,
                newPosition == null ? position : newPosition,
                newActive == null ? active : newActive,
                audit);
    }
}
