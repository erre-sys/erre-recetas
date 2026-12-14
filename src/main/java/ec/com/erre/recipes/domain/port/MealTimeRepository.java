package ec.com.erre.recipes.domain.port;

import ec.com.erre.recipes.domain.MealTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MealTimeRepository {

    /** By position, then by name. */
    List<MealTime> findAll(boolean includeInactive);

    Optional<MealTime> findById(UUID id);

    /** Another meal time ({@code exceptId} aside) has this name, ignoring case and spaces. */
    boolean existsByName(String name, UUID exceptId);

    MealTime save(MealTime mealTime);
}
