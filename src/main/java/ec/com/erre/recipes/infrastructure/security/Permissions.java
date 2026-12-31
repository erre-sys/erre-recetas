package ec.com.erre.recipes.infrastructure.security;

import java.util.Map;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

/**
 * Permissions checked by the API, and the realm roles (Keycloak, realm erre) that grant them. The
 * mapping lives in the service, so changing what a role can do is a reviewed code change.
 */
public final class Permissions {

    /** Recipes, ingredients, units and meal times, without costs. */
    public static final String RECIPES_READ = "recipes:read";

    /** Create recipes and their versions, rename or inactivate them. */
    public static final String RECIPES_EDIT = "recipes:edit";

    /** Register batches (tandas): inventory produces them with what they take. */
    public static final String BATCHES_REGISTER = "batches:register";

    /**
     * The costs: of the ingredients, the recipes and the cost settings. VENDEDOR never sees them.
     */
    public static final String COSTS_READ = "costs:read";

    /** Change the cost settings and the meal times. */
    public static final String SETTINGS_EDIT = "settings:edit";

    /** Publish again every recipe, for the initial load of the services that keep a copy. */
    public static final String EVENTS_REPLAY = "events:replay";

    private static final Map<String, Set<String>> BY_ROLE =
            Map.of(
                    "ADMIN",
                            Set.of(
                                    RECIPES_READ,
                                    RECIPES_EDIT,
                                    BATCHES_REGISTER,
                                    COSTS_READ,
                                    SETTINGS_EDIT,
                                    EVENTS_REPLAY),
                    "CAJERO", Set.of(RECIPES_READ, COSTS_READ),
                    "VENDEDOR", Set.of(RECIPES_READ));

    private Permissions() {}

    /** Whether the user of the request has the permission, such as {@link #COSTS_READ}. */
    public static boolean granted(Authentication user, String permission) {
        return user.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(permission::equals);
    }

    /** Permissions granted by a realm role; none for an unknown role. Role names are exact. */
    public static Set<String> grantedBy(String role) {
        return BY_ROLE.getOrDefault(role, Set.of());
    }
}
