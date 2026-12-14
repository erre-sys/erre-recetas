package ec.com.erre.recipes.domain;

import java.util.UUID;

public class BatchNotFoundException extends RuntimeException {

    public BatchNotFoundException(UUID id) {
        super("Batch not found: " + id);
    }
}
