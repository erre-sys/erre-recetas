package ec.com.erre.recipes.infrastructure.out.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface MealTimeJpaRepository extends JpaRepository<MealTimeEntity, UUID> {

    List<MealTimeEntity> findAllByOrderByPositionAscNameAsc();

    List<MealTimeEntity> findAllByActiveTrueOrderByPositionAscNameAsc();

    @Query(
            "SELECT count(m) > 0 FROM MealTimeEntity m"
                    + " WHERE lower(trim(m.name)) = lower(trim(:name)) AND m.id <> :exceptId")
    boolean existsByNameExcept(String name, UUID exceptId);
}
