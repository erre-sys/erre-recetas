package ec.com.erre.recipes.domain.port;

import ec.com.erre.recipes.domain.Recipe;
import ec.com.erre.recipes.domain.RecipeVersion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RecipeRepository {

    Optional<Recipe> findById(UUID id);

    ResultPage<Recipe> search(RecipeSearch search);

    /** Another recipe ({@code exceptId} aside) has this name, ignoring case and spaces. */
    boolean existsByName(String name, UUID exceptId);

    /** Stores a new recipe with its first version. */
    Recipe add(Recipe recipe, RecipeVersion first);

    /** Changes the name, meal times or state. */
    Recipe update(Recipe recipe);

    /** Stores a new version and makes it the current one. */
    Recipe addVersion(Recipe recipe, RecipeVersion version);

    Optional<RecipeVersion> findVersion(UUID recipeId, int number);

    /** Newest first. */
    List<RecipeVersion> findVersions(UUID recipeId);

    /** Every recipe, active or not, by name. */
    List<UUID> findAllIds();

    /**
     * The recipes whose current version uses the item, directly or through a sub-recipe that uses
     * it: their cost changes when the item does.
     */
    List<UUID> findIdsUsingItem(UUID itemId);
}
