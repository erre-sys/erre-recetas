package ec.com.erre.recipes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import ec.com.erre.recipes.application.BatchInput;
import ec.com.erre.recipes.application.BatchService;
import ec.com.erre.recipes.application.FormulaInput;
import ec.com.erre.recipes.application.LineInput;
import ec.com.erre.recipes.application.ProductionEvents.ProductionApplied;
import ec.com.erre.recipes.application.ProductionEvents.ProductionRegistered;
import ec.com.erre.recipes.application.ProductionEvents.ProductionRejected;
import ec.com.erre.recipes.application.QuantityInput;
import ec.com.erre.recipes.application.RecipeService;
import ec.com.erre.recipes.domain.BatchStatus;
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
 * A batch with real PostgreSQL and RabbitMQ (ADR 0031): registering it sends {@code
 * recipes.production.registered} through the outbox, and the answer of inventory changes it.
 */
@Import(EventsTestConfiguration.class)
@SpringBootTest(
        properties = {
            "erre.events.enabled=true",
            "erre.events.queue=" + EventsTestConfiguration.QUEUE,
            "erre.events.retry-backoff=50ms,50ms,50ms",
            "erre.events.relay-interval-ms=100"
        })
class BatchEventsTest {

    private static final Duration WAIT = Duration.ofSeconds(15);

    @Autowired RabbitTemplate rabbit;
    @Autowired EventMapper mapper;
    @Autowired UnitCopyRepository units;
    @Autowired IngredientRepository ingredients;
    @Autowired RecipeService recipes;
    @Autowired BatchService batches;

    private UUID batchRecipe() {
        var now = Instant.now();
        units.save(new Unit("g", "Gramo", Dimension.MASS, BigDecimal.ONE, true, true, now));
        units.save(
                new Unit(
                        "kg",
                        "Kilogramo",
                        Dimension.MASS,
                        new BigDecimal("1000"),
                        true,
                        true,
                        now));
        var flour = UUID.randomUUID();
        var dough = UUID.randomUUID();
        ingredients.save(item(flour, "Harina " + flour, IngredientKind.PURCHASED, now));
        ingredients.save(item(dough, "Masa " + dough, IngredientKind.PREPARED, now));
        return recipes.create(
                        "Masa " + dough,
                        RecipeMode.BATCH,
                        dough,
                        Set.of(),
                        new FormulaInput(
                                new QuantityInput(new BigDecimal("1000"), "g"),
                                new QuantityInput(new BigDecimal("100"), "g"),
                                10,
                                List.of(
                                        new LineInput(
                                                flour,
                                                null,
                                                new QuantityInput(new BigDecimal("600"), "g"))),
                                null),
                        "ana")
                .recipe()
                .id();
    }

    private static Ingredient item(UUID id, String name, IngredientKind kind, Instant now) {
        return new Ingredient(
                id,
                name,
                kind,
                null,
                "g",
                Dimension.MASS,
                null,
                new BigDecimal("100"),
                null,
                false,
                true,
                now);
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

    /** The next event recipes sent to inventory about {@code batchId}. */
    private ProductionRegistered sentToInventory(UUID batchId) {
        var deadline = Instant.now().plus(WAIT);
        while (Instant.now().isBefore(deadline)) {
            var message = rabbit.receive(EventsTestConfiguration.INVENTORY, 1000);
            if (message == null) {
                continue;
            }
            var event = mapper.json().readValue(message.getBody(), EventEnvelope.class);
            var data = mapper.json().treeToValue(event.data(), ProductionRegistered.class);
            if (event.type().equals("recipes.production.registered")
                    && batchId.equals(data.batchId())) {
                return data;
            }
        }
        throw new AssertionError("Recipes did not send batch " + batchId + " to inventory");
    }

    @Test
    void aBatchGoesToInventoryAndItsAnswerComesBack() {
        var batch =
                batches.register(
                        new BatchInput(
                                batchRecipe(),
                                new QuantityInput(new BigDecimal("2"), "kg"),
                                null,
                                null,
                                null),
                        "ana");

        var sent = sentToInventory(batch.id());
        assertThat(sent.quantity()).isEqualTo("2000");
        assertThat(sent.consumptions())
                .extracting(ProductionRegistered.Used::quantity)
                .containsExactly("1200");

        send(
                "inventory.production.applied",
                new ProductionApplied(
                        batch.id(), UUID.randomUUID(), 3, "2000", "g", "0.0006", "0.00069"));

        await().atMost(WAIT).until(() -> batches.get(batch.id()).status() == BatchStatus.APPLIED);
        assertThat(batches.get(batch.id()).result().productionNumber()).isEqualTo(3L);
    }

    @Test
    void aRejectedBatchKeepsTheReasonOfInventory() {
        var batch =
                batches.register(
                        new BatchInput(
                                batchRecipe(),
                                new QuantityInput(new BigDecimal("1"), "kg"),
                                null,
                                null,
                                null),
                        "ana");
        sentToInventory(batch.id());

        send(
                "inventory.production.rejected",
                new ProductionRejected(
                        batch.id(),
                        "INSUFFICIENT_STOCK",
                        "No alcanza Harina: hay 0 g y la tanda necesita 600 g.",
                        null,
                        null,
                        "0",
                        "600",
                        "g"));

        await().atMost(WAIT).until(() -> batches.get(batch.id()).status() == BatchStatus.REJECTED);
        assertThat(batches.get(batch.id()).result().rejectionCode())
                .isEqualTo("INSUFFICIENT_STOCK");
    }
}
