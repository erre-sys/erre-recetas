package ec.com.erre.recipes;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * A real PostgreSQL and RabbitMQ, with the topology of erre-deploy for recipes (here declared by
 * the test: the service never declares it).
 */
@TestConfiguration(proxyBeanMethods = false)
class EventsTestConfiguration {

    static final String QUEUE = "recetas";
    static final String DLQ = "recetas.dlq";

    /** Stands for inventory: what recipes publishes for it arrives here. */
    static final String INVENTORY = "inventario";

    /** Stands for the catalog: the recipes that recipes announces arrive here. */
    static final String CATALOG = "catalogo";

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer(DockerImageName.parse("postgres:18.1"));
    }

    @Bean
    @ServiceConnection
    RabbitMQContainer rabbitContainer() {
        return new RabbitMQContainer(DockerImageName.parse("rabbitmq:4.1"));
    }

    @Bean
    Declarables topology() {
        var events = new TopicExchange("erre.eventos");
        var failed = new DirectExchange("erre.eventos.fallidos");
        var queue =
                QueueBuilder.durable(QUEUE)
                        .quorum()
                        .deadLetterExchange(failed.getName())
                        .deadLetterRoutingKey(QUEUE)
                        .build();
        var dlq = QueueBuilder.durable(DLQ).quorum().build();
        var inventory = QueueBuilder.durable(INVENTORY).quorum().build();
        var catalog = QueueBuilder.durable(CATALOG).quorum().build();
        return new Declarables(
                events,
                failed,
                queue,
                dlq,
                inventory,
                catalog,
                BindingBuilder.bind(queue).to(events).with("inventory.unit.changed"),
                BindingBuilder.bind(queue).to(events).with("inventory.item.changed"),
                BindingBuilder.bind(queue).to(events).with("inventory.item-cost.changed"),
                BindingBuilder.bind(queue).to(events).with("inventory.production.applied"),
                BindingBuilder.bind(queue).to(events).with("inventory.production.rejected"),
                BindingBuilder.bind(inventory).to(events).with("recipes.production.registered"),
                BindingBuilder.bind(catalog).to(events).with("recipes.recipe.changed"),
                BindingBuilder.bind(dlq).to(failed).with(QUEUE));
    }
}
