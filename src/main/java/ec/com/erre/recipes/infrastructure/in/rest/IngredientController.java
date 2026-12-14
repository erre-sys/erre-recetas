package ec.com.erre.recipes.infrastructure.in.rest;

import ec.com.erre.recipes.application.IngredientService;
import ec.com.erre.recipes.domain.IngredientCost;
import ec.com.erre.recipes.domain.IngredientKind;
import ec.com.erre.recipes.domain.port.IngredientEntry;
import ec.com.erre.recipes.domain.port.IngredientSearch;
import ec.com.erre.recipes.infrastructure.security.Permissions;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The ingredients recipes can use, copied from inventory: {@code /ingredients}. Read only: they
 * change in inventory. The costs go only to whoever has {@code costs:read}.
 */
@RestController
@RequestMapping("/ingredients")
public class IngredientController {

    private static final String CAN_READ = "hasAuthority('" + Permissions.RECIPES_READ + "')";

    private final IngredientService ingredients;

    public IngredientController(IngredientService ingredients) {
        this.ingredients = ingredients;
    }

    @GetMapping
    @PreAuthorize(CAN_READ)
    public PageResponse<IngredientResponse> list(
            @RequestParam(name = "text", required = false) String text,
            @RequestParam(name = "kind", required = false) IngredientKind kind,
            @RequestParam(name = "active", required = false) Boolean active,
            @RequestParam(name = "page", defaultValue = "0")
                    @Min(value = 0, message = "{page.invalid}")
                    int page,
            @RequestParam(name = "size", defaultValue = "" + ApiPatterns.PAGE_SIZE_DEFAULT)
                    @Min(value = 1, message = "{size.invalid}")
                    @Max(value = ApiPatterns.PAGE_SIZE_MAX, message = "{size.invalid}")
                    int size,
            Authentication user) {
        boolean costs = seesCosts(user);
        return PageResponse.of(
                ingredients.search(new IngredientSearch(text, kind, active, page, size)),
                entry -> IngredientResponse.from(entry, costs));
    }

    @GetMapping("/{itemId}")
    @PreAuthorize(CAN_READ)
    public IngredientResponse get(@PathVariable("itemId") UUID itemId, Authentication user) {
        return IngredientResponse.from(ingredients.get(itemId), seesCosts(user));
    }

    private static boolean seesCosts(Authentication user) {
        return user.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(Permissions.COSTS_READ::equals);
    }

    /**
     * Contract: {@code Ingredient}.
     *
     * @param cost null without {@code costs:read}, or while inventory has not sent the costs
     */
    record IngredientResponse(
            UUID itemId,
            String name,
            String kind,
            UUID categoryId,
            String stockUnit,
            String dimension,
            String gramsPerUnit,
            String yieldPercent,
            String portionSize,
            boolean tracksLots,
            boolean active,
            CostResponse cost) {

        static IngredientResponse from(IngredientEntry entry, boolean withCosts) {
            var item = entry.ingredient();
            return new IngredientResponse(
                    item.itemId(),
                    item.name(),
                    item.kind().name(),
                    item.categoryId(),
                    item.stockUnit(),
                    item.dimension().name(),
                    Amounts.text(item.gramsPerUnit()),
                    Amounts.text(item.yieldPercent()),
                    Amounts.text(item.portionSize()),
                    item.tracksLots(),
                    item.active(),
                    withCosts && entry.cost() != null ? CostResponse.from(entry.cost()) : null);
        }
    }

    /** Contract: {@code IngredientCost}, per base unit. */
    record CostResponse(
            String averageCost,
            String averageCostWithVat,
            String lastCost,
            String lastCostWithVat) {

        static CostResponse from(IngredientCost cost) {
            return new CostResponse(
                    Amounts.text(cost.averageCost()),
                    Amounts.text(cost.averageCostWithVat()),
                    Amounts.text(cost.lastCost()),
                    Amounts.text(cost.lastCostWithVat()));
        }
    }
}
