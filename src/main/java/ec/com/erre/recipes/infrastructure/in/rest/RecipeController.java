package ec.com.erre.recipes.infrastructure.in.rest;

import ec.com.erre.recipes.application.FormulaInput;
import ec.com.erre.recipes.application.LineInput;
import ec.com.erre.recipes.application.QuantityInput;
import ec.com.erre.recipes.application.RecipeCostingService;
import ec.com.erre.recipes.application.RecipeService;
import ec.com.erre.recipes.domain.Recipe;
import ec.com.erre.recipes.domain.RecipeFormula;
import ec.com.erre.recipes.domain.RecipeMode;
import ec.com.erre.recipes.domain.port.RecipeSearch;
import ec.com.erre.recipes.infrastructure.security.Permissions;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Recipes: {@code /recipes}. Everyone reads them (VENDEDOR included: ingredients and quantities,
 * without costs); only ADMIN writes them; the cost, with {@code costs:read}.
 */
@RestController
@RequestMapping("/recipes")
public class RecipeController {

    private static final String CAN_READ = "hasAuthority('" + Permissions.RECIPES_READ + "')";
    private static final String CAN_EDIT = "hasAuthority('" + Permissions.RECIPES_EDIT + "')";

    private final RecipeService recipes;
    private final RecipeCostingService costing;

    public RecipeController(RecipeService recipes, RecipeCostingService costing) {
        this.recipes = recipes;
        this.costing = costing;
    }

    @GetMapping
    @PreAuthorize(CAN_READ)
    public PageResponse<RecipeResponses.Summary> list(
            @RequestParam(name = "text", required = false) String text,
            @RequestParam(name = "mode", required = false) RecipeMode mode,
            @RequestParam(name = "mealTimeId", required = false) UUID mealTimeId,
            @RequestParam(name = "active", required = false) Boolean active,
            @RequestParam(name = "page", defaultValue = "0")
                    @Min(value = 0, message = "{page.invalid}")
                    int page,
            @RequestParam(name = "size", defaultValue = "" + ApiPatterns.PAGE_SIZE_DEFAULT)
                    @Min(value = 1, message = "{size.invalid}")
                    @Max(value = ApiPatterns.PAGE_SIZE_MAX, message = "{size.invalid}")
                    int size) {
        return PageResponse.of(
                recipes.search(new RecipeSearch(text, mode, mealTimeId, active, page, size)),
                RecipeResponses.Summary::from);
    }

    @GetMapping("/{id}")
    @PreAuthorize(CAN_READ)
    public RecipeResponses.Details get(
            @PathVariable("id") UUID id,
            @RequestParam(name = "version", required = false)
                    @Min(value = 1, message = "{version.invalid}")
                    Integer version) {
        return RecipeResponses.Details.from(recipes.details(id, version));
    }

    @GetMapping("/{id}/versions")
    @PreAuthorize(CAN_READ)
    public List<RecipeResponses.VersionSummary> versions(@PathVariable("id") UUID id) {
        return recipes.versions(id).stream().map(RecipeResponses.VersionSummary::from).toList();
    }

    @GetMapping("/{id}/cost")
    @PreAuthorize("hasAuthority('" + Permissions.COSTS_READ + "')")
    public RecipeResponses.Cost cost(
            @PathVariable("id") UUID id,
            @RequestParam(name = "version", required = false)
                    @Min(value = 1, message = "{version.invalid}")
                    Integer version) {
        return RecipeResponses.Cost.from(costing.cost(id, version));
    }

    @PostMapping
    @PreAuthorize(CAN_EDIT)
    public ResponseEntity<RecipeResponses.Details> create(
            @Valid @RequestBody RecipeCreate request, Authentication user) {
        var created =
                recipes.create(
                        request.name().strip(),
                        request.mode(),
                        request.producedItemId(),
                        request.mealTimeIds() == null ? Set.of() : request.mealTimeIds(),
                        request.formula(),
                        user.getName());
        var location =
                ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{id}")
                        .buildAndExpand(created.recipe().id())
                        .toUri();
        return ResponseEntity.created(location).body(RecipeResponses.Details.from(created));
    }

    @PostMapping("/{id}/versions")
    @PreAuthorize(CAN_EDIT)
    public ResponseEntity<RecipeResponses.Details> newVersion(
            @PathVariable("id") UUID id, @Valid @RequestBody Formula request, Authentication user) {
        var created = recipes.newVersion(id, request.toInput(), user.getName());
        var location =
                ServletUriComponentsBuilder.fromCurrentContextPath()
                        .path("/recipes/{id}")
                        .queryParam("version", created.version().number())
                        .buildAndExpand(id)
                        .toUri();
        return ResponseEntity.created(location).body(RecipeResponses.Details.from(created));
    }

    @PatchMapping("/{id}")
    @PreAuthorize(CAN_EDIT)
    public RecipeResponses.Summary update(
            @PathVariable("id") UUID id, @Valid @RequestBody RecipeChanges request) {
        Recipe changed =
                recipes.update(
                        id,
                        request.name() == null ? null : request.name().strip(),
                        request.mealTimeIds(),
                        request.active());
        return RecipeResponses.Summary.from(changed);
    }

    // --- Bodies (contract: RecipeCreate, RecipeFormula, RecipeChanges) -------------------------

    /** An amount in a unit: {"quantity": "1.5", "unit": "kg"}. */
    record Amount(
            @NotNull(message = "{field.required}")
                    @Pattern(regexp = ApiPatterns.AMOUNT, message = "{amount.invalid}")
                    String quantity,
            @NotBlank(message = "{field.required}") String unit) {

        QuantityInput toInput() {
            return new QuantityInput(new BigDecimal(quantity), unit);
        }
    }

    record Line(
            UUID itemId,
            UUID recipeId,
            @NotNull(message = "{field.required}")
                    @Pattern(regexp = ApiPatterns.AMOUNT, message = "{amount.invalid}")
                    String quantity,
            @NotBlank(message = "{field.required}") String unit) {

        LineInput toInput() {
            return new LineInput(
                    itemId, recipeId, new QuantityInput(new BigDecimal(quantity), unit));
        }
    }

    record Formula(
            @NotNull(message = "{field.required}") @Valid Amount yield,
            @NotNull(message = "{field.required}") @Valid Amount portionSize,
            @NotNull(message = "{field.required}")
                    @Min(value = 0, message = "{minutes.invalid}")
                    @Max(value = 10_000, message = "{minutes.invalid}")
                    Integer minutes,
            @NotEmpty(message = "{lines.invalid}")
                    @Size(max = RecipeFormula.LINES_MAX, message = "{lines.invalid}")
                    List<@Valid Line> lines,
            @Pattern(regexp = ApiPatterns.NOT_BLANK, message = "{note.invalid}")
                    @Size(max = RecipeFormula.NOTE_MAX, message = "{note.invalid}")
                    String note) {

        FormulaInput toInput() {
            return new FormulaInput(
                    yield.toInput(),
                    portionSize.toInput(),
                    minutes,
                    lines.stream().map(Line::toInput).toList(),
                    note == null ? null : note.strip());
        }
    }

    record RecipeCreate(
            @NotBlank(message = "{field.required}")
                    @Size(max = Recipe.NAME_MAX, message = "{text.invalid}")
                    String name,
            @NotNull(message = "{field.required}") RecipeMode mode,
            UUID producedItemId,
            Set<UUID> mealTimeIds,
            @NotNull(message = "{field.required}") @Valid Amount yield,
            @NotNull(message = "{field.required}") @Valid Amount portionSize,
            @NotNull(message = "{field.required}")
                    @Min(value = 0, message = "{minutes.invalid}")
                    @Max(value = 10_000, message = "{minutes.invalid}")
                    Integer minutes,
            @NotEmpty(message = "{lines.invalid}")
                    @Size(max = RecipeFormula.LINES_MAX, message = "{lines.invalid}")
                    List<@Valid Line> lines,
            @Pattern(regexp = ApiPatterns.NOT_BLANK, message = "{note.invalid}")
                    @Size(max = RecipeFormula.NOTE_MAX, message = "{note.invalid}")
                    String note) {

        FormulaInput formula() {
            return new Formula(yield, portionSize, minutes, lines, note).toInput();
        }
    }

    record RecipeChanges(
            @Pattern(regexp = ApiPatterns.NOT_BLANK, message = "{text.invalid}")
                    @Size(max = Recipe.NAME_MAX, message = "{text.invalid}")
                    String name,
            Set<UUID> mealTimeIds,
            Boolean active) {}
}
