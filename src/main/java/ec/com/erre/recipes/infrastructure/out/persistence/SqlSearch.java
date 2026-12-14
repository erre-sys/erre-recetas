package ec.com.erre.recipes.infrastructure.out.persistence;

import ec.com.erre.recipes.domain.port.ResultPage;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * The filters of a search and its page, the same way in every repository. Each filter is added only
 * when its value is not null, and every value goes as a parameter: nothing the user sends is ever
 * pasted into the SQL.
 */
final class SqlSearch {

    private final StringBuilder where = new StringBuilder(" WHERE TRUE");
    private final Map<String, Object> params = new HashMap<>();

    /** {@code column = value}; an enum is compared by its name. */
    SqlSearch equal(String column, Object value) {
        var name = parameter(column);
        return condition(
                column + " = :" + name, name, value instanceof Enum<?> e ? e.name() : value);
    }

    /**
     * The searchable column (lower case, without accents) contains the text, ignoring case and
     * accents. The wildcards of LIKE are removed from the text.
     */
    SqlSearch contains(String searchColumn, String text) {
        if (text == null || text.isBlank()) {
            return this;
        }
        var cleaned = searchable(text).replace("%", "").replace("_", "");
        var name = parameter(searchColumn);
        return condition(searchColumn + " LIKE :" + name, name, "%" + cleaned + "%");
    }

    /** Any condition that uses the parameter {@code :name}, such as an {@code EXISTS}. */
    SqlSearch condition(String condition, String name, Object value) {
        if (value != null) {
            where.append(" AND ").append(condition);
            params.put(name, value);
        }
        return this;
    }

    /**
     * One page of the rows.
     *
     * @param select the SELECT and FROM, without WHERE
     * @param from the FROM to count the same rows
     * @param orderBy columns that give a stable order (end with the id)
     */
    <T> ResultPage<T> page(
            JdbcClient jdbc,
            String select,
            String from,
            String orderBy,
            int page,
            int size,
            RowMapper<T> mapper) {
        long total =
                jdbc.sql("SELECT count(*) " + from + where)
                        .params(params)
                        .query(Long.class)
                        .single();
        var content =
                jdbc.sql(select + where + " ORDER BY " + orderBy + " LIMIT :size OFFSET :offset")
                        .params(params)
                        .param("size", size)
                        .param("offset", (long) page * size)
                        .query(mapper)
                        .list();
        return new ResultPage<>(content, page, size, total);
    }

    /** Lower case and without accents: "Limón" and "LIMON" are found the same way. */
    static String searchable(String text) {
        return Normalizer.normalize(text.strip(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }

    /** {@code r.search_name} → {@code r_search_name}: a valid name for the parameter. */
    private static String parameter(String column) {
        return column.replace('.', '_');
    }
}
