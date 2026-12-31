package ec.com.erre.recipes;

import static org.assertj.core.api.Assertions.assertThat;

import ec.com.erre.recipes.application.FormulaInput;
import ec.com.erre.recipes.application.InventoryCopy.ItemCostChanged;
import ec.com.erre.recipes.application.LineInput;
import ec.com.erre.recipes.application.QuantityInput;
import ec.com.erre.recipes.application.RecipeEvents;
import ec.com.erre.recipes.application.RecipeEvents.RecipeChanged;
import ec.com.erre.recipes.application.RecipeService;
import ec.com.erre.recipes.domain.Dimension;
import ec.com.erre.recipes.domain.Ingredient;
import ec.com.erre.recipes.domain.IngredientKind;
import ec.com.erre.recipes.domain.RecipeMode;
import ec.com.erre.recipes.domain.Unit;
import ec.com.erre.recipes.domain.port.IngredientRepository;
import ec.com.erre.recipes.domain.port.UnitCopyRepository;
import ec.com.erre.recipes.infrastructure.messaging.EventEnvelope;
import ec.com.erre.recipes.infrastructure.messaging.EventMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * {@code recipes.recipe.changed} with real PostgreSQL and RabbitMQ (ADR 0031): a recipe is
 * announced when it changes and again when the cost of what it uses changes, and all of them on
 * request, for the initial load of erre-catalogo.
 */
@Import(EventsTestConfiguration.class)
@SpringBootTest(
        properties = {
            "erre.events.enabled=true",
            "erre.events.queue=" + EventsTestConfiguration.QUEUE,
            "erre.events.retry-backoff=50ms,50ms,50ms",
            "erre.events.relay-interval-ms=100"
        })
class RecipeEventsTest {

    private static final Duration WAIT = Duration.ofSeconds(15);

    @Autowired RabbitTemplate rabbit;
    @Autowired EventMapper mapper;
    @Autowired UnitCopyRepository units;
    @Autowired IngredientRepository ingredients;
    @Autowired RecipeService recipes;
    @Autowired RecipeEvents recipeEvents;

    private UUID flour;

    private UUID toOrderRecipe() {
        var now = Instant.now();
        units.save(new Unit("g", "Gramo", Dimension.MASS, BigDecimal.ONE, true, true, now));
        flour = UUID.randomUUID();
        ingredients.save(
                new Ingredient(
                        flour,
                        "Harina " + flour,
                        IngredientKind.PURCHASED,
                        null,
                        "g",
                        Dimension.MASS,
                        null,
                        new BigDecimal("100"),
                        null,
                        false,
                        true,
                        now));
        return recipes.create(
                        "Crepas " + flour,
                        RecipeMode.TO_ORDER,
                        null,
                        Set.of(),
                        new FormulaInput(
                                new QuantityInput(new BigDecimal("1000"), "g"),
                                new QuantityInput(new BigDecimal("250"), "g"),
                                10,
                                List.of(
                                        new LineInput(
                                                flour,
                                                null,
                                                new QuantityInput(new BigDecimal("500"), "g"))),
                                null),
                        "ana")
                .recipe()
                .id();
    }

    private void send(String type, Object data) {
        var id = UUID.randomUUID();
        var event =
                new EventEnvelope(
                        id, type, 1, Instant.now(), "erre-dev", mapper.json().valueToTree(data));
        rabbit.send(
                "erre.eventos",
                type,
                MessageBuilder.withBody(mapper.json().writeValueAsBytes(event))
                        .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                        .setMessageId(id.toString())
                        .build());
    }

    /** The next announcement of {@code recipeId} that erre-catalogo receives. */
    private RecipeChanged announced(UUID recipeId) {
        var deadline = Instant.now().plus(WAIT);
        while (Instant.now().isBefore(deadline)) {
            var message = rabbit.receive(EventsTestConfiguration.CATALOG, 1000);
            if (message == null) {
                continue;
            }
            var event = mapper.json().readValue(message.getBody(), EventEnvelope.class);
            var data = mapper.json().treeToValue(event.data(), RecipeChanged.class);
            if (event.type().equals(RecipeEvents.RECIPE_CHANGED)
                    && recipeId.equals(data.recipeId())) {
                return data;
            }
        }
        throw new AssertionError("Recipe " + recipeId + " was not announced");
    }

    @Test
    void aNewRecipeIsAnnouncedAndAgainWhenTheCostOfWhatItUsesArrives() {
        var id = toOrderRecipe();

        var first = announced(id);
        assertThat(first.name()).isEqualTo("Crepas " + flour);
        assertThat(first.mode()).isEqualTo("TO_ORDER");
        assertThat(first.producedItemId()).isNull();
        assertThat(first.portion().quantity()).isEqualTo("250");
        assertThat(first.portion().unit()).isEqualTo("g");
        assertThat(first.costComplete()).isFalse();
        assertThat(first.active()).isTrue();

        send(
                "inventory.item-cost.changed",
                new ItemCostChanged(flour, "0.002", "0.0023", null, null));

        var second = announced(id);
        assertThat(second.costComplete()).isTrue();
        assertThat(new BigDecimal(second.costPerPortion())).isPositive();
        assertThat(second.minimumPrice()).isNotNull();
    }

    @Test
    void everyRecipeIsAnnouncedOnRequest() {
        var id = toOrderRecipe();
        announced(id);

        assertThat(recipeEvents.announceAll()).isPositive();

        assertThat(announced(id).name()).isEqualTo("Crepas " + flour);
    }
}
