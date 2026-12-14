package ec.com.erre.recipes.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * A batch (tanda) of a BATCH recipe: registered here, produced by inventory. It starts PENDING and
 * inventory answers once: APPLIED with the production it became, or REJECTED with the reason (ADR
 * 0031). A rejected batch stays rejected; producing again is a new batch.
 *
 * @param recipeVersion the version of the formula it was made with
 * @param quantity what it makes, in the base unit {@code unit}
 * @param consumptions what it takes from inventory, as sent
 * @param result what inventory answered; null while PENDING
 */
public record Batch(
        UUID id,
        UUID recipeId,
        int recipeVersion,
        String recipeName,
        UUID producedItemId,
        BigDecimal quantity,
        String unit,
        String lotCode,
        LocalDate expiryDate,
        String note,
        List<Consumption> consumptions,
        BatchStatus status,
        Result result,
        String createdBy,
        Instant createdAt) {

    public static final int NOTE_MAX = 200;
    public static final int LOT_CODE_MAX = 40;

    /** Inventory takes up to 50 items in one production. */
    public static final int CONSUMPTIONS_MAX = 50;

    /** The reason inventory gives for a rejection is cut to this length. */
    public static final int REJECTION_DETAIL_MAX = 500;

    /**
     * What inventory answered.
     *
     * @param productionId the production of inventory (APPLIED)
     * @param productionNumber its number, to find it there (APPLIED)
     * @param unitCost what each base unit cost (APPLIED)
     * @param rejectionCode {@code INSUFFICIENT_STOCK} or {@code INVALID_BATCH} (REJECTED)
     * @param rejectionDetail in Spanish, ready to show (REJECTED)
     */
    public record Result(
            UUID productionId,
            Long productionNumber,
            BigDecimal unitCost,
            BigDecimal unitCostWithVat,
            String rejectionCode,
            String rejectionDetail,
            Instant answeredAt) {}

    public Batch {
        if (id == null || recipeId == null || producedItemId == null || createdAt == null) {
            throw new IllegalArgumentException("A batch has an id, a recipe and an item");
        }
        if (quantity == null || quantity.signum() <= 0 || unit == null) {
            throw new IllegalArgumentException("A batch makes a quantity over 0");
        }
        if (consumptions == null || consumptions.isEmpty()) {
            throw new IllegalArgumentException("A batch takes something from inventory");
        }
        if (status == null || (status == BatchStatus.PENDING) != (result == null)) {
            throw new IllegalArgumentException("Only an answered batch has a result");
        }
        consumptions = List.copyOf(consumptions);
    }

    /** Inventory produced it. */
    public Batch applied(
            UUID productionId,
            long productionNumber,
            BigDecimal unitCost,
            BigDecimal unitCostWithVat,
            Instant at) {
        return answered(
                BatchStatus.APPLIED,
                new Result(
                        productionId, productionNumber, unitCost, unitCostWithVat, null, null, at));
    }

    /** Inventory rejected it; nothing of it was applied there. */
    public Batch rejected(String code, String detail, Instant at) {
        return answered(BatchStatus.REJECTED, new Result(null, null, null, null, code, detail, at));
    }

    private Batch answered(BatchStatus newStatus, Result newResult) {
        return new Batch(
                id,
                recipeId,
                recipeVersion,
                recipeName,
                producedItemId,
                quantity,
                unit,
                lotCode,
                expiryDate,
                note,
                consumptions,
                newStatus,
                newResult,
                createdBy,
                createdAt);
    }
}
