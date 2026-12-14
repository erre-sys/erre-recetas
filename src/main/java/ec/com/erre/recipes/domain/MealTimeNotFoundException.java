package ec.com.erre.recipes.domain;

import java.util.UUID;

public class MealTimeNotFoundException extends RuntimeException {

    public MealTimeNotFoundException(UUID id) {
        super("Meal time not found: " + id);
    }
}
