package ec.com.erre.recipes.infrastructure.out.persistence;

import ec.com.erre.recipes.domain.Batch;
import ec.com.erre.recipes.domain.BatchStatus;
import ec.com.erre.recipes.domain.Consumption;
import ec.com.erre.recipes.domain.port.BatchRepository;
import ec.com.erre.recipes.domain.port.BatchSearch;
import ec.com.erre.recipes.domain.port.ResultPage;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Adapter of batches, in SQL: a batch and what it takes, written together. */
@Repository
class JdbcBatchRepository implements BatchRepository {

    private final JdbcClient jdbc;

    JdbcBatchRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Batch add(Batch batch) {
        jdbc.sql(
                        """
                        INSERT INTO batch (id, recipe_id, recipe_version, recipe_name,
                                           produced_item_id, quantity, unit, lot_code, expiry_date,
                                           note, status, created_by, created_at)
                        VALUES (:id, :recipeId, :recipeVersion, :recipeName, :producedItemId,
                                :quantity, :unit, :lotCode, :expiryDate, :note, :status,
                                :createdBy, :createdAt)
                        """)
                .param("id", batch.id())
                .param("recipeId", batch.recipeId())
                .param("recipeVersion", batch.recipeVersion())
                .param("recipeName", batch.recipeName())
                .param("producedItemId", batch.producedItemId())
                .param("quantity", batch.quantity())
                .param("unit", batch.unit())
                .param("lotCode", batch.lotCode())
                .param(
                        "expiryDate",
                        batch.expiryDate() == null ? null : Date.valueOf(batch.expiryDate()))
                .param("note", batch.note())
                .param("status", batch.status().name())
                .param("createdBy", batch.createdBy())
                .param("createdAt", Timestamp.from(batch.createdAt()))
                .update();
        int position = 0;
        for (var used : batch.consumptions()) {
            jdbc.sql(
                            """
                            INSERT INTO batch_consumption (batch_id, position, item_id, quantity,
                                                           unit)
                            VALUES (:batch, :position, :item, :quantity, :unit)
                            """)
                    .param("batch", batch.id())
                    .param("position", position++)
                    .param("item", used.itemId())
                    .param("quantity", used.quantity())
                    .param("unit", used.unit())
                    .update();
        }
        return findById(batch.id()).orElseThrow();
    }

    @Override
    public Batch update(Batch batch) {
        var result = batch.result();
        jdbc.sql(
                        """
                        UPDATE batch SET status = :status, production_id = :productionId,
                                         production_number = :productionNumber,
                                         unit_cost = :unitCost,
                                         unit_cost_with_vat = :unitCostWithVat,
                                         rejection_code = :rejectionCode,
                                         rejection_detail = :rejectionDetail,
                                         answered_at = :answeredAt
                        WHERE id = :id
                        """)
                .param("id", batch.id())
                .param("status", batch.status().name())
                .param("productionId", result == null ? null : result.productionId())
                .param("productionNumber", result == null ? null : result.productionNumber())
                .param("unitCost", result == null ? null : result.unitCost())
                .param("unitCostWithVat", result == null ? null : result.unitCostWithVat())
                .param("rejectionCode", result == null ? null : result.rejectionCode())
                .param("rejectionDetail", result == null ? null : shorten(result.rejectionDetail()))
                .param(
                        "answeredAt",
                        result == null || result.answeredAt() == null
                                ? null
                                : Timestamp.from(result.answeredAt()))
                .update();
        return findById(batch.id()).orElseThrow();
    }

    @Override
    public Optional<Batch> findById(UUID id) {
        return jdbc.sql("SELECT * FROM batch WHERE id = :id")
                .param("id", id)
                .query((row, number) -> batch(row))
                .optional();
    }

    @Override
    public ResultPage<Batch> search(BatchSearch search) {
        return new SqlSearch()
                .equal("recipe_id", search.recipeId())
                .equal("status", search.status())
                .page(
                        jdbc,
                        "SELECT * FROM batch",
                        "FROM batch",
                        "created_at DESC, id",
                        search.page(),
                        search.size(),
                        (row, number) -> batch(row));
    }

    @Override
    public List<Batch> findByStatus(BatchStatus status, Instant from, Instant to) {
        return jdbc.sql(
                        "SELECT * FROM batch WHERE status = :status"
                                + " AND created_at >= :from AND created_at <= :to"
                                + " ORDER BY created_at DESC, id")
                .param("status", status.name())
                .param("from", Timestamp.from(from))
                .param("to", Timestamp.from(to))
                .query((row, number) -> batch(row))
                .list();
    }

    private Batch batch(ResultSet row) throws SQLException {
        var id = row.getObject("id", UUID.class);
        var expiry = row.getDate("expiry_date");
        var status = BatchStatus.valueOf(row.getString("status"));
        var answeredAt = row.getTimestamp("answered_at");
        var productionNumber = row.getObject("production_number", Long.class);
        Batch.Result result =
                status == BatchStatus.PENDING
                        ? null
                        : new Batch.Result(
                                row.getObject("production_id", UUID.class),
                                productionNumber,
                                row.getBigDecimal("unit_cost"),
                                row.getBigDecimal("unit_cost_with_vat"),
                                row.getString("rejection_code"),
                                row.getString("rejection_detail"),
                                answeredAt == null ? null : answeredAt.toInstant());
        return new Batch(
                id,
                row.getObject("recipe_id", UUID.class),
                row.getInt("recipe_version"),
                row.getString("recipe_name"),
                row.getObject("produced_item_id", UUID.class),
                row.getBigDecimal("quantity"),
                row.getString("unit"),
                row.getString("lot_code"),
                expiry == null ? null : expiry.toLocalDate(),
                row.getString("note"),
                consumptions(id),
                status,
                result,
                row.getString("created_by"),
                row.getTimestamp("created_at").toInstant());
    }

    private List<Consumption> consumptions(UUID batchId) {
        return jdbc.sql("SELECT * FROM batch_consumption WHERE batch_id = :id ORDER BY position")
                .param("id", batchId)
                .query((row, number) ->
                        new Consumption(
                                row.getObject("item_id", UUID.class),
                                row.getBigDecimal("quantity"),
                                row.getString("unit")))
                .list();
    }

    /** The detail comes from inventory: it is cut to what the column holds. */
    private static String shorten(String text) {
        return text == null || text.length() <= Batch.REJECTION_DETAIL_MAX
                ? text
                : text.substring(0, Batch.REJECTION_DETAIL_MAX);
    }
}
