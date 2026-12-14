package ec.com.erre.recipes.infrastructure.out.persistence;

import ec.com.erre.recipes.domain.Dimension;
import ec.com.erre.recipes.domain.Ingredient;
import ec.com.erre.recipes.domain.IngredientCost;
import ec.com.erre.recipes.domain.IngredientKind;
import ec.com.erre.recipes.domain.port.IngredientEntry;
import ec.com.erre.recipes.domain.port.IngredientRepository;
import ec.com.erre.recipes.domain.port.IngredientSearch;
import ec.com.erre.recipes.domain.port.ResultPage;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Adapter of the copy of items and their costs, in SQL. Like the units, each save only replaces an
 * older row. The search name is stored without accents and in lower case, so "limon" finds "Limón"
 * without database extensions.
 */
@Repository
class JdbcIngredientRepository implements IngredientRepository {

    private static final String SELECT =
            """
            SELECT i.*, c.average_cost, c.average_cost_with_vat, c.last_cost,
                   c.last_cost_with_vat, c.as_of AS cost_as_of
            FROM ingredient i LEFT JOIN ingredient_cost c ON c.item_id = i.item_id
            """;

    private final JdbcClient jdbc;

    JdbcIngredientRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<IngredientEntry> findById(UUID itemId) {
        return jdbc.sql(SELECT + " WHERE i.item_id = :id")
                .param("id", itemId)
                .query((row, number) -> entry(row))
                .optional();
    }

    @Override
    public ResultPage<IngredientEntry> search(IngredientSearch search) {
        var where = new StringBuilder(" WHERE TRUE");
        Map<String, Object> params = new HashMap<>();
        if (search.text() != null && !search.text().isBlank()) {
            where.append(" AND i.search_name LIKE :text");
            params.put(
                    "text",
                    "%" + searchable(search.text()).replace("%", "").replace("_", "") + "%");
        }
        if (search.kind() != null) {
            where.append(" AND i.kind = :kind");
            params.put("kind", search.kind().name());
        }
        if (search.active() != null) {
            where.append(" AND i.active = :active");
            params.put("active", search.active());
        }
        long total =
                jdbc.sql("SELECT count(*) FROM ingredient i" + where)
                        .params(params)
                        .query(Long.class)
                        .single();
        var content =
                jdbc.sql(
                                SELECT
                                        + where
                                        + " ORDER BY i.search_name, i.item_id LIMIT :size OFFSET :offset")
                        .params(params)
                        .param("size", search.size())
                        .param("offset", (long) search.page() * search.size())
                        .query((row, number) -> entry(row))
                        .list();
        return new ResultPage<>(content, search.page(), search.size(), total);
    }

    @Override
    public boolean save(Ingredient ingredient) {
        return jdbc.sql(
                                """
                                INSERT INTO ingredient
                                    (item_id, name, search_name, kind, category_id, stock_unit,
                                     dimension, grams_per_unit, yield_percent, portion_size,
                                     tracks_lots, active, as_of)
                                VALUES (:id, :name, :searchName, :kind, :categoryId, :stockUnit,
                                        :dimension, :gramsPerUnit, :yieldPercent, :portionSize,
                                        :tracksLots, :active, :asOf)
                                ON CONFLICT (item_id) DO UPDATE SET
                                    name = EXCLUDED.name,
                                    search_name = EXCLUDED.search_name,
                                    kind = EXCLUDED.kind,
                                    category_id = EXCLUDED.category_id,
                                    stock_unit = EXCLUDED.stock_unit,
                                    dimension = EXCLUDED.dimension,
                                    grams_per_unit = EXCLUDED.grams_per_unit,
                                    yield_percent = EXCLUDED.yield_percent,
                                    portion_size = EXCLUDED.portion_size,
                                    tracks_lots = EXCLUDED.tracks_lots,
                                    active = EXCLUDED.active,
                                    as_of = EXCLUDED.as_of
                                WHERE ingredient.as_of <= EXCLUDED.as_of
                                """)
                        .param("id", ingredient.itemId())
                        .param("name", ingredient.name())
                        .param("searchName", searchable(ingredient.name()))
                        .param("kind", ingredient.kind().name())
                        .param("categoryId", ingredient.categoryId())
                        .param("stockUnit", ingredient.stockUnit())
                        .param("dimension", ingredient.dimension().name())
                        .param("gramsPerUnit", ingredient.gramsPerUnit())
                        .param("yieldPercent", ingredient.yieldPercent())
                        .param("portionSize", ingredient.portionSize())
                        .param("tracksLots", ingredient.tracksLots())
                        .param("active", ingredient.active())
                        .param("asOf", Timestamp.from(ingredient.asOf()))
                        .update()
                == 1;
    }

    @Override
    public boolean saveCost(IngredientCost cost) {
        return jdbc.sql(
                                """
                                INSERT INTO ingredient_cost
                                    (item_id, average_cost, average_cost_with_vat, last_cost,
                                     last_cost_with_vat, as_of)
                                VALUES (:id, :average, :averageWithVat, :last, :lastWithVat, :asOf)
                                ON CONFLICT (item_id) DO UPDATE SET
                                    average_cost = EXCLUDED.average_cost,
                                    average_cost_with_vat = EXCLUDED.average_cost_with_vat,
                                    last_cost = EXCLUDED.last_cost,
                                    last_cost_with_vat = EXCLUDED.last_cost_with_vat,
                                    as_of = EXCLUDED.as_of
                                WHERE ingredient_cost.as_of <= EXCLUDED.as_of
                                """)
                        .param("id", cost.itemId())
                        .param("average", cost.averageCost())
                        .param("averageWithVat", cost.averageCostWithVat())
                        .param("last", cost.lastCost())
                        .param("lastWithVat", cost.lastCostWithVat())
                        .param("asOf", Timestamp.from(cost.asOf()))
                        .update()
                == 1;
    }

    /** Lower case and without accents: "Limón" → "limon". */
    static String searchable(String text) {
        return Normalizer.normalize(text.strip(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }

    private static IngredientEntry entry(ResultSet row) throws SQLException {
        var itemId = row.getObject("item_id", UUID.class);
        var ingredient =
                new Ingredient(
                        itemId,
                        row.getString("name"),
                        IngredientKind.valueOf(row.getString("kind")),
                        row.getObject("category_id", UUID.class),
                        row.getString("stock_unit"),
                        Dimension.valueOf(row.getString("dimension")),
                        row.getBigDecimal("grams_per_unit"),
                        row.getBigDecimal("yield_percent"),
                        row.getBigDecimal("portion_size"),
                        row.getBoolean("tracks_lots"),
                        row.getBoolean("active"),
                        row.getTimestamp("as_of").toInstant());
        var costAsOf = row.getTimestamp("cost_as_of");
        var cost =
                costAsOf == null
                        ? null
                        : new IngredientCost(
                                itemId,
                                row.getBigDecimal("average_cost"),
                                row.getBigDecimal("average_cost_with_vat"),
                                row.getBigDecimal("last_cost"),
                                row.getBigDecimal("last_cost_with_vat"),
                                costAsOf.toInstant());
        return new IngredientEntry(ingredient, cost);
    }
}
