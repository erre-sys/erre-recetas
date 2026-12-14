package ec.com.erre.recipes.application;

import ec.com.erre.recipes.domain.Batch;
import ec.com.erre.recipes.domain.BatchStatus;
import ec.com.erre.recipes.domain.port.BatchRepository;
import ec.com.erre.recipes.domain.port.BatchSearch;
import ec.com.erre.recipes.domain.port.ResultPage;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Batches in memory. */
final class InMemoryBatches implements BatchRepository {

    final Map<UUID, Batch> stored = new LinkedHashMap<>();

    @Override
    public Batch add(Batch batch) {
        stored.put(batch.id(), batch);
        return batch;
    }

    @Override
    public Batch update(Batch batch) {
        stored.put(batch.id(), batch);
        return batch;
    }

    @Override
    public Optional<Batch> findById(UUID id) {
        return Optional.ofNullable(stored.get(id));
    }

    @Override
    public ResultPage<Batch> search(BatchSearch search) {
        var all =
                stored.values().stream()
                        .filter(b ->
                                search.recipeId() == null || b.recipeId().equals(search.recipeId()))
                        .filter(b -> search.status() == null || b.status() == search.status())
                        .sorted(Comparator.comparing(Batch::createdAt).reversed())
                        .toList();
        return new ResultPage<>(all, search.page(), search.size(), all.size());
    }

    @Override
    public List<Batch> findByStatus(BatchStatus status, Instant from, Instant to) {
        return stored.values().stream()
                .filter(b -> b.status() == status)
                .filter(b -> !b.createdAt().isBefore(from) && !b.createdAt().isAfter(to))
                .sorted(Comparator.comparing(Batch::createdAt).reversed())
                .toList();
    }
}
