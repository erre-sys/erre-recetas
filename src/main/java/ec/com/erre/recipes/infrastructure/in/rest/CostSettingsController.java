package ec.com.erre.recipes.infrastructure.in.rest;

import ec.com.erre.recipes.application.CostSettingsService;
import ec.com.erre.recipes.application.InvalidFieldException;
import ec.com.erre.recipes.domain.CostBasis;
import ec.com.erre.recipes.domain.CostSettings;
import ec.com.erre.recipes.domain.Decimals;
import ec.com.erre.recipes.domain.IndirectCost;
import ec.com.erre.recipes.domain.IndirectCostKind;
import ec.com.erre.recipes.infrastructure.security.Permissions;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * How the business costs its recipes: {@code /cost-settings}. Read with {@code costs:read},
 * replaced whole with {@code settings:edit}.
 */
@RestController
@RequestMapping("/cost-settings")
public class CostSettingsController {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final CostSettingsService settings;

    public CostSettingsController(CostSettingsService settings) {
        this.settings = settings;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.COSTS_READ + "')")
    public CostSettingsResponse get() {
        return CostSettingsResponse.from(settings.get());
    }

    @PutMapping
    @PreAuthorize("hasAuthority('" + Permissions.SETTINGS_EDIT + "')")
    public CostSettingsResponse replace(@Valid @RequestBody CostSettingsRequest request) {
        var target = new BigDecimal(request.targetFoodCostPercent());
        if (target.signum() == 0) {
            throw new InvalidFieldException("targetFoodCostPercent", "targetFoodCost.invalid");
        }
        var indirect = new ArrayList<IndirectCost>();
        for (int index = 0; index < request.indirectCosts().size(); index++) {
            var cost = request.indirectCosts().get(index);
            var value = new BigDecimal(cost.value());
            if (cost.kind() == IndirectCostKind.PERCENT && value.compareTo(HUNDRED) > 0) {
                throw new InvalidFieldException(
                        "indirectCosts[" + index + "].value", "indirectCost.value.invalid");
            }
            indirect.add(new IndirectCost(cost.name().strip(), cost.kind(), value));
        }
        return CostSettingsResponse.from(
                settings.replace(
                        new BigDecimal(request.costPerMinute()),
                        new BigDecimal(request.contingencyPercent()),
                        target,
                        request.costBasis(),
                        indirect));
    }

    /** Body of {@code PUT /cost-settings} (contract: {@code CostSettingsReplace}). */
    record CostSettingsRequest(
            @NotNull(message = "{field.required}")
                    @Pattern(regexp = ApiPatterns.AMOUNT, message = "{amount.invalid}")
                    String costPerMinute,
            @NotNull(message = "{field.required}")
                    @Pattern(regexp = ApiPatterns.PERCENT, message = "{percent.invalid}")
                    String contingencyPercent,
            @NotNull(message = "{field.required}")
                    @Pattern(regexp = ApiPatterns.PERCENT, message = "{targetFoodCost.invalid}")
                    String targetFoodCostPercent,
            @NotNull(message = "{field.required}") CostBasis costBasis,
            @NotNull(message = "{field.required}")
                    @Size(
                            max = CostSettings.INDIRECT_COSTS_MAX,
                            message = "{indirectCosts.invalid}")
                    List<@Valid IndirectCostRequest> indirectCosts) {}

    record IndirectCostRequest(
            @NotBlank(message = "{field.required}")
                    @Size(max = IndirectCost.NAME_MAX, message = "{indirectCost.name.invalid}")
                    String name,
            @NotNull(message = "{field.required}") IndirectCostKind kind,
            @NotNull(message = "{field.required}")
                    @Pattern(regexp = ApiPatterns.AMOUNT, message = "{indirectCost.value.invalid}")
                    String value) {}

    /** Contract: {@code CostSettings}. Without audit until the business sets them. */
    record CostSettingsResponse(
            String costPerMinute,
            String contingencyPercent,
            String targetFoodCostPercent,
            CostBasis costBasis,
            List<IndirectCostResponse> indirectCosts,
            String updatedBy,
            Instant updatedAt) {

        static CostSettingsResponse from(CostSettings settings) {
            var audit = settings.audit();
            return new CostSettingsResponse(
                    Decimals.plain(settings.costPerMinute()),
                    Decimals.plain(settings.contingencyPercent()),
                    Decimals.plain(settings.targetFoodCostPercent()),
                    settings.costBasis(),
                    settings.indirectCosts().stream()
                            .map(cost ->
                                    new IndirectCostResponse(
                                            cost.name(), cost.kind(), Decimals.plain(cost.value())))
                            .toList(),
                    audit == null
                            ? null
                            : audit.updatedBy() != null ? audit.updatedBy() : audit.createdBy(),
                    audit == null
                            ? null
                            : audit.updatedAt() != null ? audit.updatedAt() : audit.createdAt());
        }
    }

    record IndirectCostResponse(String name, IndirectCostKind kind, String value) {}
}
