package ec.com.erre.recipes.domain.port;

import ec.com.erre.recipes.domain.Ingredient;
import ec.com.erre.recipes.domain.IngredientCost;
import java.util.Optional;
import java.util.UUID;

/** The copy of the items of inventory and their costs. */
public interface IngredientRepository {

    Optional<IngredientEntry> findById(UUID itemId);

    ResultPage<IngredientEntry> search(IngredientSearch search);

    /** Keeps the item unless the copy holds a newer one; false when it was older. */
    boolean save(Ingredient ingredient);

    /** Keeps the costs unless the copy holds newer ones; false when they were older. */
    boolean saveCost(IngredientCost cost);
}
