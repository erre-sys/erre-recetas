package ec.com.erre.recipes.infrastructure.out.persistence;

import ec.com.erre.recipes.domain.Audit;
import ec.com.erre.recipes.domain.Dimension;
import ec.com.erre.recipes.domain.Recipe;
import ec.com.erre.recipes.domain.RecipeFormula;
import ec.com.erre.recipes.domain.RecipeLine;
import ec.com.erre.recipes.domain.RecipeMode;
import ec.com.erre.recipes.domain.RecipeVersion;
import ec.com.erre.recipes.domain.port.RecipeRepository;
import ec.com.erre.recipes.domain.port.RecipeSearch;
import ec.com.erre.recipes.domain.port.ResultPage;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.AuditorAware;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Adapter of recipes and their versions, in SQL: a recipe, its meal times, its versions and their
 * lines are four tables written together. Audit from the user of the token and the UTC clock, like
 * the JPA entities.
 */
@Repository
class JdbcRecipeRepository implements RecipeRepository {

    private final JdbcClient jdbc;
    private final AuditorAware<String> auditor;
    private final Clock clock;

    JdbcRecipeRepository(JdbcClient jdbc, AuditorAware<String> auditor, Clock clock) {
        this.jdbc = jdbc;
        this.auditor = auditor;
        this.clock = clock;
    }

    @Override
    public Optional<Recipe> findById(UUID id) {
        return jdbc.sql("SELECT * FROM recipe WHERE id = :id")
                .param("id", id)
                .query((row, number) -> recipe(row))
                .optional()
                .map(this::withMealTimes);
    }

    @Override
    public ResultPage<Recipe> search(RecipeSearch search) {
        var page =
                new SqlSearch()
                        .contains("r.search_name", search.text())
                        .equal("r.mode", search.mode())
                        .equal("r.active", search.active())
                        .condition(
                                "EXISTS (SELECT 1 FROM recipe_meal_time m"
                                        + " WHERE m.recipe_id = r.id AND m.meal_time_id = :mealTime)",
                                "mealTime",
                                search.mealTimeId())
                        .page(
                                jdbc,
                                "SELECT r.* FROM recipe r",
                                "FROM recipe r",
                                "r.search_name, r.id",
                                search.page(),
                                search.size(),
                                (row, number) -> recipe(row));
        return new ResultPage<>(
                page.content().stream().map(this::withMealTimes).toList(),
                page.page(),
                page.size(),
                page.totalElements());
    }

    @Override
    public boolean existsByName(String name, UUID exceptId) {
        return jdbc.sql(
                        "SELECT count(*) > 0 FROM recipe"
                                + " WHERE lower(trim(name)) = lower(trim(:name)) AND id <> :id")
                .param("name", name)
                .param("id", exceptId)
                .query(Boolean.class)
                .single();
    }

    @Override
    public Recipe add(Recipe recipe, RecipeVersion first) {
        jdbc.sql(
                        """
                        INSERT INTO recipe (id, name, search_name, mode, produced_item_id, author,
                                            active, current_version, created_by, created_at)
                        VALUES (:id, :name, :searchName, :mode, :producedItemId, :author,
                                :active, 1, :who, :when)
                        """)
                .param("id", recipe.id())
                .param("name", recipe.name())
                .param("searchName", SqlSearch.searchable(recipe.name()))
                .param("mode", recipe.mode().name())
                .param("producedItemId", recipe.producedItemId())
                .param("author", recipe.author())
                .param("active", recipe.active())
                .param("who", who())
                .param("when", now())
                .update();
        saveMealTimes(recipe);
        saveVersion(first);
        return findById(recipe.id()).orElseThrow();
    }

    @Override
    public Recipe update(Recipe recipe) {
        jdbc.sql(
                        """
                        UPDATE recipe SET name = :name, search_name = :searchName, active = :active,
                                          updated_by = :who, updated_at = :when
                        WHERE id = :id
                        """)
                .param("id", recipe.id())
                .param("name", recipe.name())
                .param("searchName", SqlSearch.searchable(recipe.name()))
                .param("active", recipe.active())
                .param("who", who())
                .param("when", now())
                .update();
        saveMealTimes(recipe);
        return findById(recipe.id()).orElseThrow();
    }

    @Override
    public Recipe addVersion(Recipe recipe, RecipeVersion version) {
        saveVersion(version);
        jdbc.sql(
                        """
                        UPDATE recipe SET current_version = :number, updated_by = :who,
                                          updated_at = :when
                        WHERE id = :id
                        """)
                .param("id", recipe.id())
                .param("number", version.number())
                .param("who", who())
                .param("when", now())
                .update();
        return findById(recipe.id()).orElseThrow();
    }

    @Override
    public Optional<RecipeVersion> findVersion(UUID recipeId, int number) {
        return jdbc.sql("SELECT * FROM recipe_version WHERE recipe_id = :id AND number = :number")
                .param("id", recipeId)
                .param("number", number)
                .query((row, index) -> version(row))
                .optional();
    }

    @Override
    public List<RecipeVersion> findVersions(UUID recipeId) {
        return jdbc.sql("SELECT * FROM recipe_version WHERE recipe_id = :id ORDER BY number DESC")
                .param("id", recipeId)
                .query((row, index) -> version(row))
                .list();
    }

    @Override
    public List<UUID> findAllIds() {
        return jdbc.sql("SELECT id FROM recipe ORDER BY search_name, id").query(UUID.class).list();
    }

    @Override
    public List<UUID> findIdsUsingItem(UUID itemId) {
        return jdbc.sql(
                        """
                        WITH RECURSIVE using_it (id) AS (
                            SELECT l.recipe_id FROM recipe_line l
                            JOIN recipe r ON r.id = l.recipe_id
                                AND r.current_version = l.version_number
                            WHERE l.item_id = :itemId
                            UNION
                            SELECT l.recipe_id FROM recipe_line l
                            JOIN recipe r ON r.id = l.recipe_id
                                AND r.current_version = l.version_number
                            JOIN using_it u ON u.id = l.sub_recipe_id
                        )
                        SELECT id FROM using_it ORDER BY id
                        """)
                .param("itemId", itemId)
                .query(UUID.class)
                .list();
    }

    private void saveMealTimes(Recipe recipe) {
        jdbc.sql("DELETE FROM recipe_meal_time WHERE recipe_id = :id")
                .param("id", recipe.id())
                .update();
        for (var mealTime : recipe.mealTimeIds()) {
            jdbc.sql(
                            "INSERT INTO recipe_meal_time (recipe_id, meal_time_id)"
                                    + " VALUES (:recipe, :mealTime)")
                    .param("recipe", recipe.id())
                    .param("mealTime", mealTime)
                    .update();
        }
    }

    private void saveVersion(RecipeVersion version) {
        var formula = version.formula();
        jdbc.sql(
                        """
                        INSERT INTO recipe_version (recipe_id, number, valid_from, yield_quantity,
                                                    yield_dimension, portion_size, minutes, note,
                                                    created_by)
                        VALUES (:id, :number, :validFrom, :yield, :dimension, :portion, :minutes,
                                :note, :createdBy)
                        """)
                .param("id", version.recipeId())
                .param("number", version.number())
                .param("validFrom", Timestamp.from(version.validFrom()))
                .param("yield", formula.yieldQuantity())
                .param("dimension", formula.yieldDimension().name())
                .param("portion", formula.portionSize())
                .param("minutes", formula.minutes())
                .param("note", formula.note())
                .param("createdBy", version.createdBy())
                .update();
        for (int position = 0; position < formula.lines().size(); position++) {
            var line = formula.lines().get(position);
            jdbc.sql(
                            """
                            INSERT INTO recipe_line (recipe_id, version_number, position, item_id,
                                                     sub_recipe_id, quantity)
                            VALUES (:id, :number, :position, :item, :subRecipe, :quantity)
                            """)
                    .param("id", version.recipeId())
                    .param("number", version.number())
                    .param("position", position)
                    .param("item", line.itemId())
                    .param("subRecipe", line.recipeId())
                    .param("quantity", line.quantity())
                    .update();
        }
    }

    private Recipe withMealTimes(Recipe recipe) {
        var mealTimes =
                jdbc.sql("SELECT meal_time_id FROM recipe_meal_time WHERE recipe_id = :id")
                        .param("id", recipe.id())
                        .query(UUID.class)
                        .list();
        return new Recipe(
                recipe.id(),
                recipe.name(),
                recipe.mode(),
                recipe.producedItemId(),
                new HashSet<>(mealTimes),
                recipe.author(),
                recipe.active(),
                recipe.currentVersion(),
                recipe.audit());
    }

    private static Recipe recipe(ResultSet row) throws SQLException {
        var updatedAt = row.getTimestamp("updated_at");
        return new Recipe(
                row.getObject("id", UUID.class),
                row.getString("name"),
                RecipeMode.valueOf(row.getString("mode")),
                row.getObject("produced_item_id", UUID.class),
                null,
                row.getString("author"),
                row.getBoolean("active"),
                row.getInt("current_version"),
                new Audit(
                        row.getString("created_by"),
                        row.getTimestamp("created_at").toInstant(),
                        row.getString("updated_by"),
                        updatedAt == null ? null : updatedAt.toInstant()));
    }

    private RecipeVersion version(ResultSet row) throws SQLException {
        var recipeId = row.getObject("recipe_id", UUID.class);
        int number = row.getInt("number");
        var lines =
                jdbc.sql(
                                "SELECT * FROM recipe_line WHERE recipe_id = :id"
                                        + " AND version_number = :number ORDER BY position")
                        .param("id", recipeId)
                        .param("number", number)
                        .query((line, index) ->
                                new RecipeLine(
                                        line.getObject("item_id", UUID.class),
                                        line.getObject("sub_recipe_id", UUID.class),
                                        line.getBigDecimal("quantity")))
                        .list();
        return new RecipeVersion(
                recipeId,
                number,
                row.getTimestamp("valid_from").toInstant(),
                new RecipeFormula(
                        row.getBigDecimal("yield_quantity"),
                        Dimension.valueOf(row.getString("yield_dimension")),
                        row.getBigDecimal("portion_size"),
                        row.getInt("minutes"),
                        lines,
                        row.getString("note")),
                row.getString("created_by"));
    }

    private String who() {
        return auditor.getCurrentAuditor().orElse("system");
    }

    private Timestamp now() {
        return Timestamp.from(clock.instant());
    }
}
