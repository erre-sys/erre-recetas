package ec.com.erre.recipes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import ec.com.erre.recipes.application.InventoryCopy.ItemChanged;
import ec.com.erre.recipes.application.InventoryCopy.ItemCostChanged;
import ec.com.erre.recipes.application.InventoryCopy.UnitChanged;
import ec.com.erre.recipes.domain.port.IngredientRepository;
import ec.com.erre.recipes.domain.port.UnitCopyRepository;
import ec.com.erre.recipes.infrastructure.messaging.EventEnvelope;
import ec.com.erre.recipes.infrastructure.messaging.EventMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * The copy of inventory fed by real events (ADR 0031), with PostgreSQL and RabbitMQ: as inventory
 * publishes them (contract {@code asyncapi/inventory-events.yaml} of erre-inventario).
 */
@Import(EventsTestConfiguration.class)
@SpringBootTest(
        properties = {
            "erre.events.enabled=true",
            "erre.events.queue=" + EventsTestConfiguration.QUEUE,
            "erre.events.retry-backoff=50ms,50ms,50ms",
            "erre.events.relay-interval-ms=100"
        })
class InventoryCopyEventsTest {

    private static final Duration WAIT = Duration.ofSeconds(15);

    @Autowired RabbitTemplate rabbit;
    @Autowired EventMapper mapper;
    @Autowired UnitCopyRepository units;
    @Autowired IngredientRepository ingredients;
    @Autowired JdbcClient jdbc;

    private void send(UUID id, String type, Instant occurredAt, Object data) {
        var event =
                new EventEnvelope(
                        id, type, 1, occurredAt, "erre-dev", mapper.json().valueToTree(data));
        rabbit.send(
                "erre.eventos",
                type,
                MessageBuilder.withBody(mapper.json().writeValueAsBytes(event))
                        .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                        .setMessageId(id.toString())
                        .build());
    }

    @Test
    void theUnitsItemsAndCostsOfInventoryArriveInTheCopy() {
        var tomato = UUID.randomUUID();
        var now = Instant.now();

        send(
                UUID.randomUUID(),
                "inventory.unit.changed",
                now,
                new UnitChanged("taza", "Taza", "VOLUME", "240.000000", false, true));
        send(
                UUID.randomUUID(),
                "inventory.item.changed",
                now,
                new ItemChanged(
                        tomato,
                        "Tomate riñón",
                        "PURCHASED",
                        UUID.randomUUID(),
                        "g",
                        "MASS",
                        null,
                        "90.00",
                        null,
                        false,
                        true));
        send(
                UUID.randomUUID(),
                "inventory.item-cost.changed",
                now,
                new ItemCostChanged(tomato, "0.002100", "0.002352", "0.0022", "0.002464"));

        await().atMost(WAIT)
                .until(() ->
                        ingredients
                                .findById(tomato)
                                .map(entry -> entry.cost() != null)
                                .orElse(false));
        var entry = ingredients.findById(tomato).orElseThrow();
        assertThat(entry.ingredient().name()).isEqualTo("Tomate riñón");
        assertThat(entry.ingredient().yieldPercent()).isEqualByComparingTo("90");
        assertThat(entry.cost().averageCostWithVat()).isEqualByComparingTo("0.002352");
        assertThat(units.findByCode("taza").orElseThrow().baseFactor()).isEqualByComparingTo("240");
    }

    @Test
    void theSameEventTwiceIsAppliedOnceAndAnOlderStateIsIgnored() {
        var garlic = UUID.randomUUID();
        var now = Instant.now();
        var event = UUID.randomUUID();
        var newer =
                new ItemChanged(
                        garlic,
                        "Ajo",
                        "PURCHASED",
                        UUID.randomUUID(),
                        "g",
                        "MASS",
                        null,
                        "80",
                        null,
                        false,
                        true);
        var older =
                new ItemChanged(
                        garlic,
                        "Ajo viejo",
                        "PURCHASED",
                        UUID.randomUUID(),
                        "g",
                        "MASS",
                        null,
                        "70",
                        null,
                        false,
                        true);

        send(event, "inventory.item.changed", now, newer);
        send(event, "inventory.item.changed", now, newer);
        send(UUID.randomUUID(), "inventory.item.changed", now.minusSeconds(60), older);
        // A marker sent after the others: once it is copied, the ones before it were handled
        var marker = UUID.randomUUID();
        send(
                UUID.randomUUID(),
                "inventory.item.changed",
                now,
                new ItemChanged(
                        marker,
                        "Marca",
                        "PURCHASED",
                        null,
                        "g",
                        "MASS",
                        null,
                        "100",
                        null,
                        false,
                        true));

        await().atMost(WAIT).until(() -> ingredients.findById(marker).isPresent());
        assertThat(ingredients.findById(garlic).orElseThrow().ingredient().name()).isEqualTo("Ajo");
        assertThat(
                        jdbc.sql("SELECT count(*) FROM processed_event WHERE event_id = :id")
                                .param("id", event)
                                .query(Long.class)
                                .single())
                .isEqualTo(1);
    }
}
