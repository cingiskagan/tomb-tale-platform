package com.tombtale.serviceinventory.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.testcontainers.rabbitmq.RabbitMQContainer;

import java.util.UUID;

import com.rabbitmq.client.ShutdownSignalException;
import com.tombtale.serviceinventory.support.RabbitTestBroker;

/**
 * The broker definitions in {@code infrastructure/rabbitmq} keep an item event that no queue binds, only inventory's
 * user publishes to item.events, and the game server's user declares only its own queues. The test loads those same
 * files, so a change that breaks any of them fails.
 */
class ItemEventsAlternateExchangeTest {

    private static final String INVENTORY_CHANGED = "inventory.changed";
    private static final String UNROUTED_QUEUE = "item.events.unrouted";
    private static final String UNBOUND_ROUTING_KEY = "item.revoked";
    private static final long RECEIVE_TIMEOUT_MILLIS = 5_000L;

    static final RabbitMQContainer RABBITMQ = RabbitTestBroker.start();

    private static final CachingConnectionFactory ADMIN = RabbitTestBroker.connectAsAdmin(RABBITMQ);

    @AfterAll
    static void closeConnection() {
        ADMIN.destroy();
    }

    /** With audit's queue gone from the exchange, inventory's event that no queue binds waits in the unrouted queue. */
    @Test
    void anEventThatNoQueueBindsLandsInTheUnroutedQueue() {
        RabbitTestBroker.unbindAudit(ADMIN, RabbitMQConfig.ITEM_EVENTS_EXCHANGE);
        RabbitTestBroker.publishAs(RABBITMQ, RabbitTestBroker.INVENTORY, RabbitMQConfig.ITEM_EVENTS_EXCHANGE,
                UNBOUND_ROUTING_KEY);

        Message message = new RabbitTemplate(ADMIN).receive(UNROUTED_QUEUE, RECEIVE_TIMEOUT_MILLIS);
        assertThat(message).isNotNull();
        assertThat(message.getMessageProperties().getReceivedRoutingKey()).isEqualTo(UNBOUND_ROUTING_KEY);
    }

    /** An instance's own queue gets inventory.changed and nothing else, and goes when its connection closes. */
    @Test
    void anInstanceGetsInventoryChangedInAQueueOfItsOwn() {
        CachingConnectionFactory gameServer = gameServerConnection();
        String queue = "game-server." + UUID.randomUUID();
        try {
            RabbitAdmin admin = new RabbitAdmin(gameServer);
            admin.declareQueue(new Queue(queue, false, true, false));
            admin.declareBinding(new Binding(queue, Binding.DestinationType.QUEUE,
                    RabbitMQConfig.ITEM_EVENTS_EXCHANGE, INVENTORY_CHANGED, null));
            RabbitTestBroker.publishAs(RABBITMQ, RabbitTestBroker.INVENTORY, RabbitMQConfig.ITEM_EVENTS_EXCHANGE,
                    "item-template.updated");
            RabbitTestBroker.publishAs(RABBITMQ, RabbitTestBroker.INVENTORY, RabbitMQConfig.ITEM_EVENTS_EXCHANGE,
                    INVENTORY_CHANGED);

            Message message = new RabbitTemplate(gameServer).receive(queue, RECEIVE_TIMEOUT_MILLIS);
            assertThat(message).isNotNull();
            assertThat(message.getMessageProperties().getReceivedRoutingKey()).isEqualTo(INVENTORY_CHANGED);
            assertThat(new RabbitTemplate(gameServer).receive(queue)).isNull();
        } finally {
            gameServer.destroy();
        }
        assertThat(new RabbitAdmin(ADMIN).getQueueProperties(queue)).isNull();
    }

    /** The game server's user binds no other key, so catalog events stay out of its reach. */
    @Test
    void theGameServerBindsNoOtherKey() {
        CachingConnectionFactory gameServer = gameServerConnection();
        String queue = "game-server." + UUID.randomUUID();
        try {
            RabbitAdmin admin = new RabbitAdmin(gameServer);
            admin.declareQueue(new Queue(queue, false, true, false));
            assertThatThrownBy(() -> admin.declareBinding(new Binding(queue, Binding.DestinationType.QUEUE,
                    RabbitMQConfig.ITEM_EVENTS_EXCHANGE, "#", null)))
                    .isInstanceOf(AmqpException.class);
        } finally {
            gameServer.destroy();
        }
    }

    /** The game server's user declares only queues named game-server.*. */
    @Test
    void theGameServerDeclaresOnlyItsOwnQueues() {
        CachingConnectionFactory gameServer = gameServerConnection();
        try {
            assertThatThrownBy(() -> new RabbitAdmin(gameServer).declareQueue(new Queue("audit.events.copy", false, true, false)))
                    .isInstanceOf(AmqpException.class);
        } finally {
            gameServer.destroy();
        }
    }

    /** The game server's user reads no queue but its own. */
    @Test
    void theGameServerReadsNoOtherQueue() {
        CachingConnectionFactory gameServer = gameServerConnection();
        try {
            assertThatThrownBy(() -> new RabbitTemplate(gameServer).receive(UNROUTED_QUEUE))
                    .isInstanceOf(AmqpException.class);
        } finally {
            gameServer.destroy();
        }
    }

    /** No other user publishes to item.events, so none can forge a grant and complete a purchase. */
    @ParameterizedTest
    @ValueSource(strings = {RabbitTestBroker.PLAYER, RabbitTestBroker.COMMERCE, RabbitTestBroker.AUDIT,
            RabbitTestBroker.GAME_SERVER})
    void noOtherUserPublishesItemEvents(String user) {
        assertThatThrownBy(() -> RabbitTestBroker.publishAs(RABBITMQ, user, RabbitMQConfig.ITEM_EVENTS_EXCHANGE,
                "item.granted"))
                .isInstanceOfAny(AmqpException.class, ShutdownSignalException.class)
                .hasStackTraceContaining("ACCESS_REFUSED");
    }

    private static CachingConnectionFactory gameServerConnection() {
        return RabbitTestBroker.connect(RABBITMQ, RabbitTestBroker.GAME_SERVER);
    }
}
