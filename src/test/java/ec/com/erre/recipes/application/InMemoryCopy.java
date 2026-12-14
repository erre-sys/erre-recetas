package ec.com.erre.recipes.application;

import ec.com.erre.recipes.domain.Ingredient;
import ec.com.erre.recipes.domain.IngredientCost;
import ec.com.erre.recipes.domain.Unit;
import ec.com.erre.recipes.domain.port.IngredientEntry;
import ec.com.erre.recipes.domain.port.IngredientRepository;
import ec.com.erre.recipes.domain.port.IngredientSearch;
import ec.com.erre.recipes.domain.port.ResultPage;
import ec.com.erre.recipes.domain.port.UnitCopyRepository;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** The copy of inventory in memory, with the same rule as the database: the newest wins. */
final class InMemoryCopy {

    private InMemoryCopy() {}

    private static boolean newer(Instant stored, Instant incoming) {
        return stored == null || !incoming.isBefore(stored);
    }

    static final class Units implements UnitCopyRepository {
        final Map<String, Unit> stored = new LinkedHashMap<>();

        @Override
        public List<Unit> findAll() {
            return stored.values().stream()
                    .sorted(Comparator.comparing(Unit::dimension).thenComparing(Unit::baseFactor))
                    .toList();
        }

        @Override
        public Optional<Unit> findByCode(String code) {
            return Optional.ofNullable(stored.get(code));
        }

        @Override
        public boolean save(Unit unit) {
            var current = stored.get(unit.code());
            if (!newer(current == null ? null : current.asOf(), unit.asOf())) {
                return false;
            }
            stored.put(unit.code(), unit);
            return true;
        }
    }

    static final class Ingredients implements IngredientRepository {
        final Map<UUID, Ingredient> items = new LinkedHashMap<>();
        final Map<UUID, IngredientCost> costs = new LinkedHashMap<>();

        @Override
        public Optional<IngredientEntry> findById(UUID itemId) {
            return Optional.ofNullable(items.get(itemId))
                    .map(item -> new IngredientEntry(item, costs.get(itemId)));
        }

        @Override
        public ResultPage<IngredientEntry> search(IngredientSearch search) {
            var all =
                    items.values().stream()
                            .sorted(Comparator.comparing(Ingredient::name))
                            .map(item -> new IngredientEntry(item, costs.get(item.itemId())))
                            .toList();
            return new ResultPage<>(all, search.page(), search.size(), all.size());
        }

        @Override
        public boolean save(Ingredient ingredient) {
            var current = items.get(ingredient.itemId());
            if (!newer(current == null ? null : current.asOf(), ingredient.asOf())) {
                return false;
            }
            items.put(ingredient.itemId(), ingredient);
            return true;
        }

        @Override
        public boolean saveCost(IngredientCost cost) {
            var current = costs.get(cost.itemId());
            if (!newer(current == null ? null : current.asOf(), cost.asOf())) {
                return false;
            }
            costs.put(cost.itemId(), cost);
            return true;
        }
    }
}
