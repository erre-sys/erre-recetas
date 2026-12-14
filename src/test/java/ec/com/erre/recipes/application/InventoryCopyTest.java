package ec.com.erre.recipes.application;

import static org.assertj.core.api.Assertions.assertThat;

import ec.com.erre.recipes.application.InventoryCopy.ItemChanged;
import ec.com.erre.recipes.application.InventoryCopy.ItemCostChanged;
import ec.com.erre.recipes.application.InventoryCopy.UnitChanged;
import ec.com.erre.recipes.domain.Dimension;
import ec.com.erre.recipes.domain.IngredientKind;
import ec.com.erre.recipes.domain.port.ReceivedEvent;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The events of inventory keep the copy; one that arrives late never replaces a newer state. */
class InventoryCopyTest {

    private static final Instant EARLIER = Instant.parse("2026-12-13T15:00:00Z");
    private static final Instant LATER = Instant.parse("2026-12-13T15:05:00Z");

    private final InMemoryCopy.Units units = new InMemoryCopy.Units();
    private final InMemoryCopy.Ingredients ingredients = new InMemoryCopy.Ingredients();
    private final InventoryCopy.Units unitHandler = new InventoryCopy.Units(units);
    private final InventoryCopy.Items itemHandler = new InventoryCopy.Items(ingredients);
    private final InventoryCopy.Costs costHandler = new InventoryCopy.Costs(ingredients);

    private final UUID onion = UUID.randomUUID();
    private final UUID vegetables = UUID.randomUUID();

    private static <T> ReceivedEvent<T> at(Instant when, T data) {
        return new ReceivedEvent<>(UUID.randomUUID(), when, data);
    }

    private ItemChanged onion(String name) {
        return new ItemChanged(
                onion, name, "PURCHASED", vegetables, "g", "MASS", null, "85", null, false, true);
    }

    @Test
    void theyHandleTheEventsOfInventory() {
        assertThat(unitHandler.type()).isEqualTo("inventory.unit.changed");
        assertThat(unitHandler.dataType()).isEqualTo(UnitChanged.class);
        assertThat(itemHandler.type()).isEqualTo("inventory.item.changed");
        assertThat(itemHandler.dataType()).isEqualTo(ItemChanged.class);
        assertThat(costHandler.type()).isEqualTo("inventory.item-cost.changed");
        assertThat(costHandler.dataType()).isEqualTo(ItemCostChanged.class);
    }

    @Test
    void aUnitOfInventoryIsCopied() {
        unitHandler.handle(
                at(EARLIER, new UnitChanged("taza", "Taza", "VOLUME", "240", false, true)));

        var cup = units.findByCode("taza").orElseThrow();
        assertThat(cup.dimension()).isEqualTo(Dimension.VOLUME);
        assertThat(cup.baseFactor()).isEqualByComparingTo("240");
        assertThat(cup.asOf()).isEqualTo(EARLIER);
    }

    @Test
    void anItemIsCopiedWithItsWholeState() {
        itemHandler.handle(at(EARLIER, onion("Cebolla paiteña")));

        var copy = ingredients.findById(onion).orElseThrow().ingredient();
        assertThat(copy.name()).isEqualTo("Cebolla paiteña");
        assertThat(copy.kind()).isEqualTo(IngredientKind.PURCHASED);
        assertThat(copy.categoryId()).isEqualTo(vegetables);
        assertThat(copy.yieldPercent()).isEqualByComparingTo("85");
        assertThat(copy.gramsPerUnit()).isNull();
    }

    @Test
    void anOlderStateThatArrivesLateDoesNotReplaceTheNewerOne() {
        itemHandler.handle(at(LATER, onion("Cebolla roja")));
        itemHandler.handle(at(EARLIER, onion("Cebolla paiteña")));

        assertThat(ingredients.findById(onion).orElseThrow().ingredient().name())
                .isEqualTo("Cebolla roja");
    }

    @Test
    void theCostsAreKeptEvenBeforeTheItemArrives() {
        costHandler.handle(
                at(EARLIER, new ItemCostChanged(onion, "0.0012", "0.001344", null, null)));
        assertThat(ingredients.findById(onion)).isEmpty();

        itemHandler.handle(at(EARLIER, onion("Cebolla paiteña")));

        var entry = ingredients.findById(onion).orElseThrow();
        assertThat(entry.cost().averageCost()).isEqualByComparingTo("0.0012");
        assertThat(entry.cost().lastCost()).isNull();
    }

    @Test
    void olderCostsDoNotReplaceNewerOnes() {
        costHandler.handle(
                at(LATER, new ItemCostChanged(onion, "0.0015", "0.00168", "0.0016", "0.001792")));
        costHandler.handle(
                at(EARLIER, new ItemCostChanged(onion, "0.0012", "0.001344", null, null)));

        assertThat(ingredients.costs.get(onion).averageCost()).isEqualByComparingTo("0.0015");
        assertThat(ingredients.costs.get(onion).lastCostWithVat()).isEqualByComparingTo("0.001792");
    }
}
