package ec.com.erre.recipes.application;

import ec.com.erre.recipes.domain.IngredientNotFoundException;
import ec.com.erre.recipes.domain.port.IngredientEntry;
import ec.com.erre.recipes.domain.port.IngredientRepository;
import ec.com.erre.recipes.domain.port.IngredientSearch;
import ec.com.erre.recipes.domain.port.ResultPage;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The ingredients recipes can use (copied from inventory). Who sees costs: the REST adapter. */
@Service
@Transactional(readOnly = true)
public class IngredientService {

    private final IngredientRepository ingredients;

    public IngredientService(IngredientRepository ingredients) {
        this.ingredients = ingredients;
    }

    public ResultPage<IngredientEntry> search(IngredientSearch search) {
        return ingredients.search(search);
    }

    public IngredientEntry get(UUID itemId) {
        return ingredients
                .findById(itemId)
                .orElseThrow(() -> new IngredientNotFoundException(itemId));
    }
}
