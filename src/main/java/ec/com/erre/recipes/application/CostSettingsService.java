package ec.com.erre.recipes.application;

import ec.com.erre.recipes.domain.CostBasis;
import ec.com.erre.recipes.domain.CostSettings;
import ec.com.erre.recipes.domain.IndirectCost;
import ec.com.erre.recipes.domain.port.CostSettingsRepository;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The cost settings of the business: read with the costs, changed only by ADMIN. */
@Service
@Transactional(readOnly = true)
public class CostSettingsService {

    private final CostSettingsRepository settings;
    private final ApplicationEventPublisher changes;

    /** Changing them changes the cost of every recipe: {@link RecipeEvents} tells the others. */
    @Autowired
    public CostSettingsService(CostSettingsRepository settings, ApplicationEventPublisher changes) {
        this.settings = settings;
        this.changes = changes;
    }

    /** Without telling anyone, for the tests of the use cases. */
    public CostSettingsService(CostSettingsRepository settings) {
        this(settings, change -> {});
    }

    /** The settings of the business, or the defaults until it sets them. */
    public CostSettings get() {
        return settings.find().orElse(CostSettings.DEFAULT);
    }

    /** Replaces them whole. Indirect cost names may not repeat. */
    @Transactional
    public CostSettings replace(
            BigDecimal costPerMinute,
            BigDecimal contingencyPercent,
            BigDecimal targetFoodCostPercent,
            CostBasis costBasis,
            List<IndirectCost> indirectCosts) {
        int repeated = CostSettings.repeatedName(indirectCosts);
        if (repeated >= 0) {
            throw new InvalidFieldException(
                    "indirectCosts[" + repeated + "].name", "indirectCost.name.repeated");
        }
        var audit = settings.find().map(CostSettings::audit).orElse(null);
        changes.publishEvent(new RecipeEvents.AllTouched());
        return settings.save(
                new CostSettings(
                        costPerMinute,
                        contingencyPercent,
                        targetFoodCostPercent,
                        costBasis,
                        indirectCosts,
                        audit));
    }
}
