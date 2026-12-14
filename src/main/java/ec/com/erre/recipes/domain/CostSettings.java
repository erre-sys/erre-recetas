package ec.com.erre.recipes.domain;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/**
 * How the business costs its recipes (one for the installation): what a minute of work costs, the
 * indirect costs, the contingency and the food cost it aims for.
 *
 * <ul>
 *   <li>indirect = minutes × cost per minute + amounts per portion + percents of the ingredients
 *   <li>total = (ingredients + indirect) × (1 + contingency)
 *   <li>minimum price = cost per portion ÷ target food cost
 * </ul>
 *
 * @param contingencyPercent margin for what is not measured, 0 to 100
 * @param targetFoodCostPercent the part of the price the food may take, more than 0 and up to 100
 * @param audit null until the business changes them for the first time
 */
public record CostSettings(
        BigDecimal costPerMinute,
        BigDecimal contingencyPercent,
        BigDecimal targetFoodCostPercent,
        CostBasis costBasis,
        List<IndirectCost> indirectCosts,
        Audit audit) {

    static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    public static final int INDIRECT_COSTS_MAX = 20;

    /** Until the business sets them: nothing indirect, a target food cost of 30%, without VAT. */
    public static final CostSettings DEFAULT =
            new CostSettings(
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.valueOf(30),
                    CostBasis.WITHOUT_VAT,
                    List.of(),
                    null);

    public CostSettings {
        if (costPerMinute == null || costPerMinute.signum() < 0) {
            throw new IllegalArgumentException("Cost per minute is required and not negative");
        }
        if (contingencyPercent == null
                || contingencyPercent.signum() < 0
                || contingencyPercent.compareTo(HUNDRED) > 0) {
            throw new IllegalArgumentException("Contingency goes from 0 to 100");
        }
        if (targetFoodCostPercent == null
                || targetFoodCostPercent.signum() <= 0
                || targetFoodCostPercent.compareTo(HUNDRED) > 0) {
            throw new IllegalArgumentException("Target food cost goes from more than 0 to 100");
        }
        if (costBasis == null || indirectCosts == null) {
            throw new IllegalArgumentException("Cost basis and indirect costs are required");
        }
        indirectCosts = List.copyOf(indirectCosts);
        if (indirectCosts.size() > INDIRECT_COSTS_MAX) {
            throw new IllegalArgumentException("Up to 20 indirect costs");
        }
        if (repeatedName(indirectCosts) >= 0) {
            throw new IllegalArgumentException("Indirect cost names are unique");
        }
    }

    /**
     * Index of the first indirect cost whose name repeats an earlier one (ignoring case), or -1.
     */
    public static int repeatedName(List<IndirectCost> costs) {
        var seen = new HashSet<String>();
        for (int index = 0; index < costs.size(); index++) {
            if (!seen.add(costs.get(index).name().strip().toLowerCase(Locale.ROOT))) {
                return index;
            }
        }
        return -1;
    }
}
