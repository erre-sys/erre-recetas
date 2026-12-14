package ec.com.erre.recipes.infrastructure.out.persistence;

import ec.com.erre.recipes.domain.Audit;
import ec.com.erre.recipes.domain.CostBasis;
import ec.com.erre.recipes.domain.CostSettings;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.domain.Persistable;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/** The only row of cost_settings (one per installation, id 1), with its indirect costs. */
@Entity
@Table(name = "cost_settings")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
class CostSettingsEntity implements Persistable<Short> {

    static final short ONLY_ID = 1;

    @Id private Short id = ONLY_ID;

    @Column(name = "cost_per_minute", nullable = false, precision = 19, scale = 6)
    private BigDecimal costPerMinute;

    @Column(name = "contingency_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal contingencyPercent;

    @Column(name = "target_food_cost_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal targetFoodCostPercent;

    @Enumerated(EnumType.STRING)
    @Column(name = "cost_basis", nullable = false, length = 12)
    private CostBasis costBasis;

    @ElementCollection
    @CollectionTable(
            name = "cost_settings_indirect",
            joinColumns = @JoinColumn(name = "settings_id"))
    @OrderColumn(name = "position")
    private List<IndirectCostEmbeddable> indirectCosts = new ArrayList<>();

    // Who and when, filled in by Spring Data auditing from the user in the token (ADR 0029: UTC).
    @CreatedBy
    @Column(name = "created_by", nullable = false, length = 100, updatable = false)
    private String createdBy;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedBy
    @Column(name = "updated_by", length = 100)
    private String updatedBy;

    @LastModifiedDate
    @Column(name = "updated_at")
    private Instant updatedAt;

    /** Not stored yet: the first save inserts the row. */
    @Override
    public boolean isNew() {
        return createdAt == null;
    }

    void copy(CostSettings settings) {
        costPerMinute = settings.costPerMinute();
        contingencyPercent = settings.contingencyPercent();
        targetFoodCostPercent = settings.targetFoodCostPercent();
        costBasis = settings.costBasis();
        indirectCosts.clear();
        settings.indirectCosts()
                .forEach(cost -> indirectCosts.add(IndirectCostEmbeddable.from(cost)));
    }

    CostSettings toDomain() {
        return new CostSettings(
                costPerMinute,
                contingencyPercent,
                targetFoodCostPercent,
                costBasis,
                indirectCosts.stream().map(IndirectCostEmbeddable::toDomain).toList(),
                new Audit(createdBy, createdAt, updatedBy, updatedAt));
    }
}
