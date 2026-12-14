package ec.com.erre.recipes.infrastructure.out.persistence;

import ec.com.erre.recipes.domain.MealTime;
import ec.com.erre.recipes.domain.port.MealTimeRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Adapter: implements the domain port with JPA. */
@Repository
class JpaMealTimeRepository implements MealTimeRepository {

    private final MealTimeJpaRepository jpa;

    JpaMealTimeRepository(MealTimeJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public List<MealTime> findAll(boolean includeInactive) {
        var rows =
                includeInactive
                        ? jpa.findAllByOrderByPositionAscNameAsc()
                        : jpa.findAllByActiveTrueOrderByPositionAscNameAsc();
        return rows.stream().map(MealTimeEntity::toDomain).toList();
    }

    @Override
    public Optional<MealTime> findById(UUID id) {
        return jpa.findById(id).map(MealTimeEntity::toDomain);
    }

    @Override
    public boolean existsByName(String name, UUID exceptId) {
        return jpa.existsByNameExcept(name, exceptId);
    }

    /** Flushes so the audit is in the result. */
    @Override
    public MealTime save(MealTime mealTime) {
        var entity = jpa.findById(mealTime.id()).orElseGet(MealTimeEntity::new);
        entity.copy(mealTime);
        return jpa.saveAndFlush(entity).toDomain();
    }
}
