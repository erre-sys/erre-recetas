package ec.com.erre.recipes.domain.port;

import ec.com.erre.recipes.domain.Unit;
import java.util.List;
import java.util.Optional;

/** The copy of the units of inventory. */
public interface UnitCopyRepository {

    /** Every unit, active or not, by dimension and then by base factor. */
    List<Unit> findAll();

    Optional<Unit> findByCode(String code);

    /**
     * Keeps the unit unless the copy already holds a newer one ({@code asOf}). Returns false when
     * it was older and nothing changed.
     */
    boolean save(Unit unit);
}
