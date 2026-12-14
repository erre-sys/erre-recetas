package ec.com.erre.recipes.infrastructure.out.persistence;

import ec.com.erre.recipes.domain.IndirectCost;
import ec.com.erre.recipes.domain.IndirectCostKind;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One row of cost_settings_indirect, in the order the business wrote them. */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
class IndirectCostEmbeddable {

    @Column(nullable = false, length = IndirectCost.NAME_MAX)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private IndirectCostKind kind;

    @Column(nullable = false, precision = 19, scale = 6)
    private BigDecimal value;

    static IndirectCostEmbeddable from(IndirectCost cost) {
        var row = new IndirectCostEmbeddable();
        row.setName(cost.name());
        row.setKind(cost.kind());
        row.setValue(cost.value());
        return row;
    }

    IndirectCost toDomain() {
        return new IndirectCost(name, kind, value);
    }
}
