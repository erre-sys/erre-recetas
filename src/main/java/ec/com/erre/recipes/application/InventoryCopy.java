package ec.com.erre.recipes.application;

import ec.com.erre.recipes.domain.Dimension;
import ec.com.erre.recipes.domain.Ingredient;
import ec.com.erre.recipes.domain.IngredientCost;
import ec.com.erre.recipes.domain.IngredientKind;
import ec.com.erre.recipes.domain.Unit;
import ec.com.erre.recipes.domain.port.EventHandler;
import ec.com.erre.recipes.domain.port.IngredientRepository;
import ec.com.erre.recipes.domain.port.ReceivedEvent;
import ec.com.erre.recipes.domain.port.UnitCopyRepository;
import java.math.BigDecimal;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * The copy of erre-inventario that recipes costs with (contract: {@code asyncapi/inventory-events
 * .yaml} in erre-inventario). Each event carries the whole new state: it replaces the copy, unless
 * the copy already holds a newer one, because an event may arrive late.
 */
public final class InventoryCopy {

    private static final Logger log = LoggerFactory.getLogger(InventoryCopy.class);

    private InventoryCopy() {}

    /** Data of {@code inventory.unit.changed}, version 1. Amounts as text. */
    public record UnitChanged(
            String code,
            String name,
            String dimension,
            String baseFactor,
            boolean standard,
            boolean active) {}

    /** Data of {@code inventory.item.changed}, version 1. Amounts as text. */
    public record ItemChanged(
            UUID itemId,
            String name,
            String kind,
            UUID categoryId,
            String stockUnit,
            String dimension,
            String gramsPerUnit,
            String yieldPercent,
            String portionSize,
            boolean tracksLots,
            boolean active) {}

    /** Data of {@code inventory.item-cost.changed}, version 1: per base unit. */
    public record ItemCostChanged(
            UUID itemId,
            String averageCost,
            String averageCostWithVat,
            String lastCost,
            String lastCostWithVat) {}

    @Component
    public static class Units implements EventHandler<UnitChanged> {

        private final UnitCopyRepository units;

        public Units(UnitCopyRepository units) {
            this.units = units;
        }

        @Override
        public String type() {
            return "inventory.unit.changed";
        }

        @Override
        public Class<UnitChanged> dataType() {
            return UnitChanged.class;
        }

        @Override
        public void handle(ReceivedEvent<UnitChanged> event) {
            var data = event.data();
            var copied =
                    units.save(
                            new Unit(
                                    data.code(),
                                    data.name(),
                                    Dimension.valueOf(data.dimension()),
                                    new BigDecimal(data.baseFactor()),
                                    data.standard(),
                                    data.active(),
                                    event.occurredAt()));
            skipped(copied, "unit", data.code());
        }
    }

    @Component
    public static class Items implements EventHandler<ItemChanged> {

        private final IngredientRepository ingredients;
        private final ApplicationEventPublisher changes;

        /** A changed item changes the cost of the recipes that use it: they are announced. */
        @Autowired
        public Items(IngredientRepository ingredients, ApplicationEventPublisher changes) {
            this.ingredients = ingredients;
            this.changes = changes;
        }

        /** Without telling anyone, for the tests. */
        public Items(IngredientRepository ingredients) {
            this(ingredients, change -> {});
        }

        @Override
        public String type() {
            return "inventory.item.changed";
        }

        @Override
        public Class<ItemChanged> dataType() {
            return ItemChanged.class;
        }

        @Override
        public void handle(ReceivedEvent<ItemChanged> event) {
            var data = event.data();
            var copied =
                    ingredients.save(
                            new Ingredient(
                                    data.itemId(),
                                    data.name(),
                                    IngredientKind.valueOf(data.kind()),
                                    data.categoryId(),
                                    data.stockUnit(),
                                    Dimension.valueOf(data.dimension()),
                                    amount(data.gramsPerUnit()),
                                    new BigDecimal(data.yieldPercent()),
                                    amount(data.portionSize()),
                                    data.tracksLots(),
                                    data.active(),
                                    event.occurredAt()));
            skipped(copied, "item", data.itemId());
            if (copied) {
                changes.publishEvent(new RecipeEvents.ItemTouched(data.itemId()));
            }
        }
    }

    @Component
    public static class Costs implements EventHandler<ItemCostChanged> {

        private final IngredientRepository ingredients;
        private final ApplicationEventPublisher changes;

        /** A changed item changes the cost of the recipes that use it: they are announced. */
        @Autowired
        public Costs(IngredientRepository ingredients, ApplicationEventPublisher changes) {
            this.ingredients = ingredients;
            this.changes = changes;
        }

        /** Without telling anyone, for the tests. */
        public Costs(IngredientRepository ingredients) {
            this(ingredients, change -> {});
        }

        @Override
        public String type() {
            return "inventory.item-cost.changed";
        }

        @Override
        public Class<ItemCostChanged> dataType() {
            return ItemCostChanged.class;
        }

        @Override
        public void handle(ReceivedEvent<ItemCostChanged> event) {
            var data = event.data();
            var copied =
                    ingredients.saveCost(
                            new IngredientCost(
                                    data.itemId(),
                                    new BigDecimal(data.averageCost()),
                                    new BigDecimal(data.averageCostWithVat()),
                                    amount(data.lastCost()),
                                    amount(data.lastCostWithVat()),
                                    event.occurredAt()));
            skipped(copied, "costs of item", data.itemId());
            if (copied) {
                changes.publishEvent(new RecipeEvents.ItemTouched(data.itemId()));
            }
        }
    }

    private static BigDecimal amount(String text) {
        return text == null ? null : new BigDecimal(text);
    }

    private static void skipped(boolean copied, String what, Object key) {
        if (!copied) {
            log.info("Copy of {} {} not replaced: it already holds a newer one", what, key);
        }
    }
}
