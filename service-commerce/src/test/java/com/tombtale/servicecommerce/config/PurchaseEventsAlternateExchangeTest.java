package com.tombtale.servicecommerce.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.testcontainers.rabbitmq.RabbitMQContainer;

import com.rabbitmq.client.ShutdownSignalException;
import com.tombtale.servicecommerce.support.RabbitTestBroker;

/**
 * The broker definitions in {@code infrastructure/rabbitmq} keep a purchase event that no queue binds, and only
 * commerce's user publishes to purchase.events. The test loads those same files.
 */
class PurchaseEventsAlternateExchangeTest {

    private static final String UNROUTED_QUEUE = "purchase.events.unrouted";
    private static final String UNBOUND_ROUTING_KEY = "purchase.refunded";
    private static final long RECEIVE_TIMEOUT_MILLIS = 5_000L;

    static final RabbitMQContainer RABBITMQ = RabbitTestBroker.start();

    private static final CachingConnectionFactory ADMIN = RabbitTestBroker.connectAsAdmin(RABBITMQ);

    @AfterAll
    static void closeConnection() {
        ADMIN.destroy();
    }

    /** With audit's queue gone from the exchange, commerce's event that no queue binds waits in the unrouted queue. */
    @Test
    void anEventThatNoQueueBindsLandsInTheUnroutedQueue() {
        RabbitTestBroker.unbindAudit(ADMIN, RabbitMQConfig.PURCHASE_EVENTS_EXCHANGE);
        RabbitTestBroker.publishAs(RABBITMQ, RabbitTestBroker.COMMERCE, RabbitMQConfig.PURCHASE_EVENTS_EXCHANGE,
                UNBOUND_ROUTING_KEY);

        Message message = new RabbitTemplate(ADMIN).receive(UNROUTED_QUEUE, RECEIVE_TIMEOUT_MILLIS);
        assertThat(message).isNotNull();
        assertThat(message.getMessageProperties().getReceivedRoutingKey()).isEqualTo(UNBOUND_ROUTING_KEY);
    }

    /** No other user publishes to purchase.events, so none can forge a purchase and mint items. */
    @ParameterizedTest
    @ValueSource(strings = {RabbitTestBroker.PLAYER, RabbitTestBroker.INVENTORY, RabbitTestBroker.AUDIT,
            RabbitTestBroker.GAME_SERVER})
    void noOtherUserPublishesPurchaseEvents(String user) {
        assertThatThrownBy(() -> RabbitTestBroker.publishAs(RABBITMQ, user, RabbitMQConfig.PURCHASE_EVENTS_EXCHANGE,
                "purchase.created"))
                .isInstanceOfAny(AmqpException.class, ShutdownSignalException.class)
                .hasStackTraceContaining("ACCESS_REFUSED");
    }

    /** No user publishes through the default exchange, which would put a purchase straight into inventory's queue. */
    @ParameterizedTest
    @ValueSource(strings = {RabbitTestBroker.PLAYER, RabbitTestBroker.COMMERCE, RabbitTestBroker.INVENTORY,
            RabbitTestBroker.AUDIT, RabbitTestBroker.GAME_SERVER})
    void noUserPublishesThroughTheDefaultExchange(String user) {
        assertThatThrownBy(() -> RabbitTestBroker.publishAs(RABBITMQ, user, "", "inventory.purchase-created"))
                .isInstanceOfAny(AmqpException.class, ShutdownSignalException.class)
                .hasStackTraceContaining("ACCESS_REFUSED");
    }

    /** No service declares a queue, even one named after it: only definitions.json makes them. */
    @ParameterizedTest
    @CsvSource({RabbitTestBroker.PLAYER + ", player.extra", RabbitTestBroker.COMMERCE + ", commerce.extra",
            RabbitTestBroker.INVENTORY + ", inventory.extra", RabbitTestBroker.AUDIT + ", audit.extra"})
    void noServiceDeclaresAQueue(String user, String queue) {
        CachingConnectionFactory service = RabbitTestBroker.connect(RABBITMQ, user);
        try {
            assertThatThrownBy(() -> new RabbitAdmin(service).declareQueue(new Queue(queue)))
                    .isInstanceOf(AmqpException.class)
                    .hasStackTraceContaining("ACCESS_REFUSED");
        } finally {
            service.destroy();
        }
    }
}
