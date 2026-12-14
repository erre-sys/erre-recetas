package ec.com.erre.recipes.domain.port;

import ec.com.erre.recipes.domain.Batch;
import ec.com.erre.recipes.domain.BatchStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BatchRepository {

    Batch add(Batch batch);

    /** Stores the answer of inventory: status and result. */
    Batch update(Batch batch);

    Optional<Batch> findById(UUID id);

    ResultPage<Batch> search(BatchSearch search);

    /**
     * Batches in {@code status} registered from {@code from} to {@code to}, both included, newest
     * first.
     */
    List<Batch> findByStatus(BatchStatus status, Instant from, Instant to);
}
