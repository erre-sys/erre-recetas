package ec.com.erre.recipes.application;

import ec.com.erre.recipes.application.ProductionEvents.ProductionApplied;
import ec.com.erre.recipes.application.ProductionEvents.ProductionRejected;
import ec.com.erre.recipes.domain.Batch;
import ec.com.erre.recipes.domain.BatchStatus;
import ec.com.erre.recipes.domain.port.BatchRepository;
import ec.com.erre.recipes.domain.port.EventHandler;
import ec.com.erre.recipes.domain.port.ReceivedEvent;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * What inventory answered about a batch. Inventory answers once per batch; a batch already
 * answered, or one this service does not know, is left as it is.
 */
public final class ProductionAnswers {

    private static final Logger log = LoggerFactory.getLogger(ProductionAnswers.class);

    private ProductionAnswers() {}

    @Component
    public static class Applied implements EventHandler<ProductionApplied> {

        private final BatchRepository batches;

        public Applied(BatchRepository batches) {
            this.batches = batches;
        }

        @Override
        public String type() {
            return ProductionEvents.APPLIED;
        }

        @Override
        public Class<ProductionApplied> dataType() {
            return ProductionApplied.class;
        }

        @Override
        public void handle(ReceivedEvent<ProductionApplied> event) {
            var data = event.data();
            answer(
                    batches,
                    data.batchId(),
                    batch ->
                            batch.applied(
                                    data.productionId(),
                                    data.productionNumber(),
                                    number(data.unitCost()),
                                    number(data.unitCostWithVat()),
                                    event.occurredAt()));
        }
    }

    @Component
    public static class Rejected implements EventHandler<ProductionRejected> {

        private final BatchRepository batches;

        public Rejected(BatchRepository batches) {
            this.batches = batches;
        }

        @Override
        public String type() {
            return ProductionEvents.REJECTED;
        }

        @Override
        public Class<ProductionRejected> dataType() {
            return ProductionRejected.class;
        }

        @Override
        public void handle(ReceivedEvent<ProductionRejected> event) {
            var data = event.data();
            answer(
                    batches,
                    data.batchId(),
                    batch -> batch.rejected(data.code(), data.detail(), event.occurredAt()));
        }
    }

    private static void answer(
            BatchRepository batches, UUID batchId, UnaryOperator<Batch> answered) {
        if (batchId == null) {
            throw new IllegalArgumentException("An answer without the id of its batch");
        }
        var batch = batches.findById(batchId).orElse(null);
        if (batch == null) {
            log.warn("Inventory answered about batch {}, which recipes does not know", batchId);
            return;
        }
        if (batch.status() != BatchStatus.PENDING) {
            log.warn("Batch {} was already {}: the new answer is ignored", batchId, batch.status());
            return;
        }
        batches.update(answered.apply(batch));
    }

    private static BigDecimal number(String text) {
        return text == null ? null : new BigDecimal(text);
    }
}
