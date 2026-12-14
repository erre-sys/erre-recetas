package ec.com.erre.recipes.domain.port;

import ec.com.erre.recipes.domain.CostSettings;
import java.util.Optional;

/** The cost settings of the installation: one, or none until the business sets them. */
public interface CostSettingsRepository {

    Optional<CostSettings> find();

    CostSettings save(CostSettings settings);
}
