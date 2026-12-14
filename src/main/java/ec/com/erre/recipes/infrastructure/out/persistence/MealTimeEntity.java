package ec.com.erre.recipes.infrastructure.out.persistence;

import ec.com.erre.recipes.domain.Audit;
import ec.com.erre.recipes.domain.MealTime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.domain.Persistable;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Row of meal_time. The id comes from the use case, so {@link #isNew()} decides insert or update.
 */
@Entity
@Table(name = "meal_time")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
class MealTimeEntity implements Persistable<UUID> {

    @Id private UUID id;

    @Column(nullable = false, length = MealTime.NAME_MAX)
    private String name;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false)
    private boolean active;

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

    @Override
    public boolean isNew() {
        return createdAt == null;
    }

    void copy(MealTime mealTime) {
        id = mealTime.id();
        name = mealTime.name();
        position = mealTime.position();
        active = mealTime.active();
    }

    MealTime toDomain() {
        return new MealTime(
                id, name, position, active, new Audit(createdBy, createdAt, updatedBy, updatedAt));
    }
}
