package ec.com.erre.recipes.infrastructure.out.persistence;

import ec.com.erre.recipes.domain.CostSettings;
import ec.com.erre.recipes.domain.port.CostSettingsRepository;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** Adapter: implements the domain port with JPA. */
@Repository
class JpaCostSettingsRepository implements CostSettingsRepository {

    private final CostSettingsJpaRepository jpa;

    JpaCostSettingsRepository(CostSettingsJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<CostSettings> find() {
        return jpa.findById(CostSettingsEntity.ONLY_ID).map(CostSettingsEntity::toDomain);
    }

    /**
     * Changes the stored row, or creates it the first time. Flushes so the audit (filled in when
     * the row reaches the database) is in the result.
     */
    @Override
    public CostSettings save(CostSettings settings) {
        var entity = jpa.findById(CostSettingsEntity.ONLY_ID).orElseGet(CostSettingsEntity::new);
        entity.copy(settings);
        return jpa.saveAndFlush(entity).toDomain();
    }
}
