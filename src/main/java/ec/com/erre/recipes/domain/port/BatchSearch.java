package ec.com.erre.recipes.domain.port;

import ec.com.erre.recipes.domain.BatchStatus;
import java.util.UUID;

/** Batches of a recipe and in a status (both optional), newest first. */
public record BatchSearch(UUID recipeId, BatchStatus status, int page, int size) {}
