package ec.com.erre.recipes.application;

import java.util.List;
import java.util.UUID;

/**
 * The conversation about a batch with erre-inventario (ADR 0031, contract {@code
 * asyncapi/recipes-events.yaml}): recipes publishes {@value #REGISTERED}, inventory answers {@value
 * #APPLIED} or {@value #REJECTED}. Amounts as text.
 */
public final class ProductionEvents {

    public static final String REGISTERED = "recipes.production.registered";
    public static final String APPLIED = "inventory.production.applied";
    public static final String REJECTED = "inventory.production.rejected";

    private ProductionEvents() {}

    /** Data of {@value #REGISTERED}, version 1. Quantities in base units (g, ml, unit). */
    public record ProductionRegistered(
            UUID batchId,
            UUID itemId,
            String quantity,
            String unit,
            String note,
            String lotCode,
            String expiryDate,
            List<Used> consumptions) {

        public record Used(UUID itemId, String quantity, String unit) {}
    }

    /** Data of {@value #APPLIED}, version 1 (contract of erre-inventario). */
    public record ProductionApplied(
            UUID batchId,
            UUID productionId,
            long productionNumber,
            String quantity,
            String stockUnit,
            String unitCost,
            String unitCostWithVat) {}

    /** Data of {@value #REJECTED}, version 1 (contract of erre-inventario). */
    public record ProductionRejected(
            UUID batchId,
            String code,
            String detail,
            UUID itemId,
            String field,
            String available,
            String requested,
            String stockUnit) {}
}
