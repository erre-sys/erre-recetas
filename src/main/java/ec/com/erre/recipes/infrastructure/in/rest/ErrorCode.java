package ec.com.erre.recipes.infrastructure.in.rest;

/**
 * Stable error identifiers for clients (contract: {@code Problem.code}). Titles and details are in
 * {@code messages.properties}, under {@code problem.<CODE>.title} and {@code
 * problem.<CODE>.detail}.
 */
enum ErrorCode {
    VALIDATION_FAILED,
    INGREDIENT_NOT_FOUND,
    MEAL_TIME_NOT_FOUND,
    MEAL_TIME_ALREADY_EXISTS,
    RECIPE_NOT_FOUND,
    RECIPE_ALREADY_EXISTS,
    BATCH_NOT_FOUND,
    FORBIDDEN,
    UNSUPPORTED_MEDIA_TYPE
}
