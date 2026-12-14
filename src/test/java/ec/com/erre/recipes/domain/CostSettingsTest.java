package ec.com.erre.recipes.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CostSettingsTest {

    private static CostSettings with(
            String minute, String contingency, String target, List<IndirectCost> costs) {
        return new CostSettings(
                new BigDecimal(minute),
                new BigDecimal(contingency),
                new BigDecimal(target),
                CostBasis.WITHOUT_VAT,
                costs,
                null);
    }

    private static IndirectCost packaging(String name) {
        return new IndirectCost(name, IndirectCostKind.PER_PORTION, new BigDecimal("0.35"));
    }

    @Test
    void theDefaultsCostOnlyIngredientsAimingAtThirtyPercent() {
        assertThat(CostSettings.DEFAULT.costPerMinute()).isZero();
        assertThat(CostSettings.DEFAULT.targetFoodCostPercent()).isEqualByComparingTo("30");
        assertThat(CostSettings.DEFAULT.costBasis()).isEqualTo(CostBasis.WITHOUT_VAT);
        assertThat(CostSettings.DEFAULT.indirectCosts()).isEmpty();
    }

    @Test
    void validSettingsKeepTheirIndirectCostsInOrder() {
        var settings =
                with(
                        "0.08",
                        "5",
                        "30",
                        List.of(
                                packaging("Envase"),
                                new IndirectCost(
                                        "Merma", IndirectCostKind.PERCENT, new BigDecimal("3"))));

        assertThat(settings.indirectCosts())
                .extracting(IndirectCost::name)
                .containsExactly("Envase", "Merma");
    }

    @Test
    void negativeOrOutOfRangeValuesAreRejected() {
        assertThatThrownBy(() -> with("-1", "0", "30", List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> with("0", "101", "30", List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> with("0", "0", "0", List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> with("0", "0", "100.01", List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void indirectCostNamesDoNotRepeatIgnoringCase() {
        var repeated = List.of(packaging("Envase"), packaging("  envase "));

        assertThat(CostSettings.repeatedName(repeated)).isEqualTo(1);
        assertThatThrownBy(() -> with("0", "0", "30", repeated))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void upToTwentyIndirectCosts() {
        var many = new ArrayList<IndirectCost>();
        for (int index = 0; index < 21; index++) {
            many.add(packaging("Costo " + index));
        }

        assertThatThrownBy(() -> with("0", "0", "30", many))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(with("0", "0", "30", many.subList(0, 20)).indirectCosts()).hasSize(20);
    }

    @Test
    void aPercentGoesUpToOneHundredAndNothingIsNegative() {
        assertThatThrownBy(() ->
                        new IndirectCost("Merma", IndirectCostKind.PERCENT, new BigDecimal("101")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                        new IndirectCost(
                                "Envase", IndirectCostKind.PER_PORTION, new BigDecimal("-1")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () -> new IndirectCost(" ", IndirectCostKind.PER_PORTION, BigDecimal.ONE))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(
                        new IndirectCost(
                                        "Envase",
                                        IndirectCostKind.PER_PORTION,
                                        new BigDecimal("150"))
                                .value())
                .isEqualByComparingTo("150");
    }
}
