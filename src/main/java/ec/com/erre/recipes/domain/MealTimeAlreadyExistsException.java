package ec.com.erre.recipes.domain;

/** Another meal time has that name already, ignoring case. */
public class MealTimeAlreadyExistsException extends RuntimeException {

    public MealTimeAlreadyExistsException(String name) {
        super("Meal time already exists: " + name);
    }
}
