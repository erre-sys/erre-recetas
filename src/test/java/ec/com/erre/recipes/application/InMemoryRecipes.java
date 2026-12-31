package ec.com.erre.recipes.application;

import ec.com.erre.recipes.domain.Recipe;
import ec.com.erre.recipes.domain.RecipeVersion;
import ec.com.erre.recipes.domain.port.RecipeRepository;
import ec.com.erre.recipes.domain.port.RecipeSearch;
import ec.com.erre.recipes.domain.port.ResultPage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Recipes and their versions in memory. */
final class InMemoryRecipes implements RecipeRepository {

    final Map<UUID, Recipe> recipes = new LinkedHashMap<>();
    final List<RecipeVersion> versions = new ArrayList<>();

    @Override
    public Optional<Recipe> findById(UUID id) {
        return Optional.ofNullable(recipes.get(id));
    }

    @Override
    public ResultPage<Recipe> search(RecipeSearch search) {
        var all = recipes.values().stream().sorted(Comparator.comparing(Recipe::name)).toList();
        return new ResultPage<>(all, search.page(), search.size(), all.size());
    }

    @Override
    public boolean existsByName(String name, UUID exceptId) {
        return recipes.values().stream()
                .anyMatch(recipe ->
                        !recipe.id().equals(exceptId)
                                && recipe.name()
                                        .strip()
                                        .toLowerCase(Locale.ROOT)
                                        .equals(name.strip().toLowerCase(Locale.ROOT)));
    }

    @Override
    public Recipe add(Recipe recipe, RecipeVersion first) {
        recipes.put(recipe.id(), recipe);
        versions.add(first);
        return recipe;
    }

    @Override
    public Recipe update(Recipe recipe) {
        recipes.put(recipe.id(), recipe);
        return recipe;
    }

    @Override
    public Recipe addVersion(Recipe recipe, RecipeVersion version) {
        versions.add(version);
        var current = recipe.withVersion(version.number());
        recipes.put(recipe.id(), current);
        return current;
    }

    @Override
    public Optional<RecipeVersion> findVersion(UUID recipeId, int number) {
        return versions.stream()
                .filter(version ->
                        version.recipeId().equals(recipeId) && version.number() == number)
                .findFirst();
    }

    @Override
    public List<RecipeVersion> findVersions(UUID recipeId) {
        return versions.stream()
                .filter(version -> version.recipeId().equals(recipeId))
                .sorted(Comparator.comparingInt(RecipeVersion::number).reversed())
                .toList();
    }

    @Override
    public List<UUID> findAllIds() {
        return recipes.values().stream()
                .sorted(Comparator.comparing(Recipe::name))
                .map(Recipe::id)
                .toList();
    }

    @Override
    public List<UUID> findIdsUsingItem(UUID itemId) {
        var found = new LinkedHashSet<UUID>();
        boolean grew = true;
        while (grew) {
            grew = false;
            for (var recipe : recipes.values()) {
                var lines =
                        findVersion(recipe.id(), recipe.currentVersion())
                                .orElseThrow()
                                .formula()
                                .lines();
                boolean uses =
                        lines.stream()
                                .anyMatch(line ->
                                        itemId.equals(line.itemId())
                                                || found.contains(line.recipeId()));
                if (uses && found.add(recipe.id())) {
                    grew = true;
                }
            }
        }
        return List.copyOf(found);
    }
}
