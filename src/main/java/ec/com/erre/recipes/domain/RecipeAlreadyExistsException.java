package ec.com.erre.recipes.domain;

/** Another recipe has that name already, ignoring case. */
public class RecipeAlreadyExistsException extends RuntimeException {

    public RecipeAlreadyExistsException(String name) {
        super("Recipe already exists: " + name);
    }
}
