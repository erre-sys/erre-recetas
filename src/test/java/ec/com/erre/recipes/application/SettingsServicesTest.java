package ec.com.erre.recipes.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.com.erre.recipes.domain.Audit;
import ec.com.erre.recipes.domain.CostBasis;
import ec.com.erre.recipes.domain.CostSettings;
import ec.com.erre.recipes.domain.IndirectCost;
import ec.com.erre.recipes.domain.IndirectCostKind;
import ec.com.erre.recipes.domain.MealTime;
import ec.com.erre.recipes.domain.MealTimeAlreadyExistsException;
import ec.com.erre.recipes.domain.MealTimeNotFoundException;
import ec.com.erre.recipes.domain.port.CostSettingsRepository;
import ec.com.erre.recipes.domain.port.MealTimeRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** The cost settings and the meal times of the business. */
class SettingsServicesTest {

    private static final class StoredSettings implements CostSettingsRepository {
        CostSettings stored;

        @Override
        public Optional<CostSettings> find() {
            return Optional.ofNullable(stored);
        }

        @Override
        public CostSettings save(CostSettings settings) {
            var audit = new Audit("eromero", Instant.parse("2026-12-13T15:00:00Z"), null, null);
            stored =
                    new CostSettings(
                            settings.costPerMinute(),
                            settings.contingencyPercent(),
                            settings.targetFoodCostPercent(),
                            settings.costBasis(),
                            settings.indirectCosts(),
                            audit);
            return stored;
        }
    }

    private static final class StoredMealTimes implements MealTimeRepository {
        final List<MealTime> stored = new ArrayList<>();

        @Override
        public List<MealTime> findAll(boolean includeInactive) {
            return stored.stream()
                    .filter(mealTime -> includeInactive || mealTime.active())
                    .sorted(Comparator.comparingInt(MealTime::position))
                    .toList();
        }

        @Override
        public Optional<MealTime> findById(UUID id) {
            return stored.stream().filter(mealTime -> mealTime.id().equals(id)).findFirst();
        }

        @Override
        public boolean existsByName(String name, UUID exceptId) {
            return stored.stream()
                    .anyMatch(mealTime ->
                            !mealTime.id().equals(exceptId)
                                    && mealTime.name()
                                            .strip()
                                            .toLowerCase(Locale.ROOT)
                                            .equals(name.strip().toLowerCase(Locale.ROOT)));
        }

        @Override
        public MealTime save(MealTime mealTime) {
            stored.removeIf(existing -> existing.id().equals(mealTime.id()));
            stored.add(mealTime);
            return mealTime;
        }
    }

    private final StoredSettings settingsStore = new StoredSettings();
    private final CostSettingsService settings = new CostSettingsService(settingsStore);
    private final StoredMealTimes mealTimeStore = new StoredMealTimes();
    private final AtomicInteger next = new AtomicInteger();
    private final MealTimeService mealTimes =
            new MealTimeService(
                    mealTimeStore,
                    () ->
                            UUID.fromString(
                                    "00000000-0000-0000-0000-00000000000"
                                            + next.incrementAndGet()));

    // --- Cost settings ----------------------------------------------------------------------

    @Test
    void untilTheBusinessSetsThemTheDefaultsApply() {
        assertThat(settings.get()).isEqualTo(CostSettings.DEFAULT);
    }

    @Test
    void theSettingsAreReplacedWhole() {
        var stored =
                settings.replace(
                        new BigDecimal("0.08"),
                        new BigDecimal("5"),
                        new BigDecimal("28"),
                        CostBasis.WITH_VAT,
                        List.of(
                                new IndirectCost(
                                        "Envase",
                                        IndirectCostKind.PER_PORTION,
                                        new BigDecimal("0.35"))));

        assertThat(settings.get()).isEqualTo(stored);
        assertThat(stored.costBasis()).isEqualTo(CostBasis.WITH_VAT);
        assertThat(stored.audit().createdBy()).isEqualTo("eromero");
    }

    @Test
    void aRepeatedIndirectCostNameIsRejectedOnItsField() {
        var costs =
                List.of(
                        new IndirectCost("Envase", IndirectCostKind.PER_PORTION, BigDecimal.ONE),
                        new IndirectCost("Merma", IndirectCostKind.PERCENT, BigDecimal.ONE),
                        new IndirectCost("ENVASE", IndirectCostKind.PER_PORTION, BigDecimal.ONE));

        assertThatThrownBy(() ->
                        settings.replace(
                                BigDecimal.ZERO,
                                BigDecimal.ZERO,
                                BigDecimal.TEN,
                                CostBasis.WITHOUT_VAT,
                                costs))
                .isInstanceOfSatisfying(
                        InvalidFieldException.class,
                        invalid -> {
                            assertThat(invalid.field()).isEqualTo("indirectCosts[2].name");
                            assertThat(invalid.messageKey())
                                    .isEqualTo("indirectCost.name.repeated");
                        });
        assertThat(settingsStore.stored).isNull();
    }

    // --- Meal times ---------------------------------------------------------------------------

    @Test
    void aNewMealTimeGoesLastAndStartsActive() {
        mealTimes.create("Desayuno", null);
        var lunch = mealTimes.create("Almuerzo", null);

        assertThat(lunch.position()).isEqualTo(1);
        assertThat(lunch.active()).isTrue();
        assertThat(mealTimes.list(false))
                .extracting(MealTime::name)
                .containsExactly("Desayuno", "Almuerzo");
    }

    @Test
    void aMealTimeCanGoWhereTheAdminSays() {
        assertThat(mealTimes.create("Brunch", 7).position()).isEqualTo(7);
    }

    @Test
    void aRepeatedNameIgnoringCaseIsRejected() {
        mealTimes.create("Cena", null);

        assertThatThrownBy(() -> mealTimes.create(" cena ", null))
                .isInstanceOf(MealTimeAlreadyExistsException.class);
    }

    @Test
    void aMealTimeIsRenamedMovedOrInactivated() {
        var dinner = mealTimes.create("Cena", null);
        mealTimes.create("Almuerzo", null);

        var changed = mealTimes.update(dinner.id(), "Merienda", 4, false);

        assertThat(changed).isEqualTo(new MealTime(dinner.id(), "Merienda", 4, false, null));
        assertThat(mealTimes.list(false)).extracting(MealTime::name).containsExactly("Almuerzo");
        assertThat(mealTimes.list(true)).hasSize(2);
    }

    @Test
    void renamingToTheNameOfAnotherIsRejectedButKeepingItsOwnIsNot() {
        var dinner = mealTimes.create("Cena", null);
        mealTimes.create("Almuerzo", null);

        assertThatThrownBy(() -> mealTimes.update(dinner.id(), "almuerzo", null, null))
                .isInstanceOf(MealTimeAlreadyExistsException.class);
        assertThat(mealTimes.update(dinner.id(), "CENA", null, null).name()).isEqualTo("CENA");
    }

    @Test
    void anUpdateWithNothingLeavesItAsItIs() {
        var dinner = mealTimes.create("Cena", null);

        assertThat(mealTimes.update(dinner.id(), null, null, null)).isEqualTo(dinner);
    }

    @Test
    void anUnknownMealTimeIsNotFound() {
        var unknown = UUID.randomUUID();
        assertThatThrownBy(() -> mealTimes.update(unknown, "Cena", null, null))
                .isInstanceOf(MealTimeNotFoundException.class);
    }
}
