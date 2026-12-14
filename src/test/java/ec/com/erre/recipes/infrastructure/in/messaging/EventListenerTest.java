package ec.com.erre.recipes.infrastructure.in.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.com.erre.recipes.domain.port.EventHandler;
import ec.com.erre.recipes.domain.port.ReceivedEvent;
import ec.com.erre.recipes.infrastructure.messaging.EventEnvelope;
import ec.com.erre.recipes.infrastructure.messaging.EventMapper;
import ec.com.erre.recipes.infrastructure.messaging.EventsProperties;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** What the listener does with each message, without RabbitMQ: retries, DLQ, unknown types. */
class EventListenerTest {

    private static final String TYPE = "test.thing.happened";

    private final EventMapper mapper =
            new EventMapper(
                    JsonMapper.builder()
                            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                            .build());
    private final FakeIncoming incoming = new FakeIncoming();
    private final EventsProperties properties =
            new EventsProperties(
                    true,
                    "erre.eventos",
                    "recetas",
                    "erre-dev",
                    List.of(Duration.ZERO, Duration.ZERO, Duration.ZERO),
                    50,
                    Duration.ofSeconds(5),
                    Duration.ofDays(7));

    private static final class Handler implements EventHandler<Map<String, String>> {
        private final String type;

        Handler(String type) {
            this.type = type;
        }

        @Override
        public String type() {
            return type;
        }

        @Override
        @SuppressWarnings("unchecked")
        public Class<Map<String, String>> dataType() {
            return (Class<Map<String, String>>) (Class<?>) Map.class;
        }

        @Override
        public void handle(ReceivedEvent<Map<String, String>> event) {
            // FakeIncoming stands for the one that would call it
        }
    }

    /**
     * Stands for the transactional part: answers with the outcomes it is given, one per call (true:
     * applied; false: already applied; null: fails), and counts the calls.
     */
    private static final class FakeIncoming extends IncomingEvents {
        private final AtomicInteger calls = new AtomicInteger();
        private List<Boolean> outcomes = List.of(true);

        FakeIncoming() {
            super(null, null, null);
        }

        FakeIncoming answering(Boolean... outcomes) {
            this.outcomes = Arrays.asList(outcomes);
            return this;
        }

        @Override
        public <T> boolean apply(EventEnvelope event, EventHandler<T> handler) {
            int call = calls.getAndIncrement();
            var outcome = outcomes.get(Math.min(call, outcomes.size() - 1));
            if (outcome == null) {
                throw new IllegalStateException("Falla a propósito");
            }
            return outcome;
        }

        int calls() {
            return calls.get();
        }
    }

    @SuppressWarnings("unchecked")
    private EventListener listener(EventHandler<?>... handlers) {
        var beans = new DefaultListableBeanFactory();
        for (int index = 0; index < handlers.length; index++) {
            beans.registerSingleton("handler" + index, handlers[index]);
        }
        ObjectProvider<EventHandler<?>> provider =
                (ObjectProvider<EventHandler<?>>)
                        (ObjectProvider<?>) beans.getBeanProvider(EventHandler.class);
        return new EventListener(incoming, mapper, properties, provider);
    }

    private Message message(String type) {
        var event =
                new EventEnvelope(
                        UUID.randomUUID(),
                        type,
                        1,
                        Instant.now(),
                        "erre-dev",
                        mapper.json().valueToTree(Map.of("what", "algo")));
        return MessageBuilder.withBody(mapper.json().writeValueAsBytes(event)).build();
    }

    @Test
    void anEventIsGivenToTheHandlerOfItsType() {
        listener(new Handler(TYPE)).onMessage(message(TYPE));

        assertThat(incoming.calls()).isEqualTo(1);
    }

    @Test
    void anEventAlreadyAppliedIsConfirmedWithoutError() {
        incoming.answering(false);

        listener(new Handler(TYPE)).onMessage(message(TYPE));

        assertThat(incoming.calls()).isEqualTo(1);
    }

    @Test
    void aFailureIsRetriedAndThenItWorks() {
        incoming.answering(null, true);

        listener(new Handler(TYPE)).onMessage(message(TYPE));

        assertThat(incoming.calls()).isEqualTo(2);
    }

    @Test
    void anEventThatKeepsFailingGoesToTheDlqAfterItsRetries() {
        incoming.answering((Boolean) null);
        var listener = listener(new Handler(TYPE));
        var message = message(TYPE);

        assertThatThrownBy(() -> listener.onMessage(message))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        // The first attempt and its three retries
        assertThat(incoming.calls()).isEqualTo(4);
    }

    @Test
    void aMessageThatIsNotAnEventGoesStraightToTheDlq() {
        var listener = listener(new Handler(TYPE));
        var message =
                MessageBuilder.withBody("no soy un evento".getBytes(StandardCharsets.UTF_8))
                        .build();

        assertThatThrownBy(() -> listener.onMessage(message))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        assertThat(incoming.calls()).isZero();
    }

    @Test
    void anEventWithoutIdOrTypeGoesStraightToTheDlq() {
        var listener = listener(new Handler(TYPE));
        var message =
                MessageBuilder.withBody("{\"version\": 1}".getBytes(StandardCharsets.UTF_8))
                        .build();

        assertThatThrownBy(() -> listener.onMessage(message))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
    }

    @Test
    void anEventWithoutHandlerIsConfirmedAndIgnored() {
        listener(new Handler(TYPE)).onMessage(message("other.thing.happened"));

        assertThat(incoming.calls()).isZero();
    }

    @Test
    void twoHandlersForTheSameTypeAreAMistake() {
        assertThatThrownBy(() -> listener(new Handler(TYPE), new Handler(TYPE)))
                .isInstanceOf(IllegalStateException.class);
    }
}
