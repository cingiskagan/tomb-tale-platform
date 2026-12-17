package com.tombtale.serviceplayer.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rabbitmq.client.ShutdownSignalException;
import com.tombtale.serviceplayer.support.RabbitTestBroker;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.testcontainers.rabbitmq.RabbitMQContainer;

/**
 * The broker definitions in {@code infrastructure/rabbitmq} keep a player event that no queue binds, and only
 * service-player's user publishes to player.events. The test loads those same files.
 */
class PlayerEventsAlternateExchangeTest {

    private static final String UNROUTED_QUEUE = "player.events.unrouted";
    private static final String UNBOUND_ROUTING_KEY = "player.renamed";
    private static final long RECEIVE_TIMEOUT_MILLIS = 5_000L;

    static final RabbitMQContainer RABBITMQ = RabbitTestBroker.start();

    private static final CachingConnectionFactory ADMIN = RabbitTestBroker.connectAsAdmin(RABBITMQ);

    @AfterAll
    static void closeConnection() {
        ADMIN.destroy();
    }

    /** With audit's queue gone from the exchange, service-player's event that no queue binds waits in the unrouted queue. */
    @Test
    void anEventThatNoQueueBindsLandsInTheUnroutedQueue() {
        RabbitTestBroker.unbindAudit(ADMIN, RabbitMQConfig.PLAYER_EVENTS_EXCHANGE);
        RabbitTestBroker.publishAs(RABBITMQ, RabbitTestBroker.PLAYER, RabbitMQConfig.PLAYER_EVENTS_EXCHANGE,
                UNBOUND_ROUTING_KEY);

        Message message = new RabbitTemplate(ADMIN).receive(UNROUTED_QUEUE, RECEIVE_TIMEOUT_MILLIS);
        assertThat(message).isNotNull();
        assertThat(message.getMessageProperties().getReceivedRoutingKey()).isEqualTo(UNBOUND_ROUTING_KEY);
    }

    /** No other user publishes to player.events, so none can forge a new character. */
    @ParameterizedTest
    @ValueSource(strings = {RabbitTestBroker.COMMERCE, RabbitTestBroker.INVENTORY, RabbitTestBroker.AUDIT,
            RabbitTestBroker.GAME_SERVER})
    void noOtherUserPublishesPlayerEvents(String user) {
        assertThatThrownBy(() -> RabbitTestBroker.publishAs(RABBITMQ, user, RabbitMQConfig.PLAYER_EVENTS_EXCHANGE,
                "player.created"))
                .isInstanceOfAny(AmqpException.class, ShutdownSignalException.class)
                .hasStackTraceContaining("ACCESS_REFUSED");
    }

    /** service-player's user may neither declare nor delete player.events, though its queues' names start alike. */
    @Test
    void servicePlayerCannotDeclareOrDeleteTheExchange() {
        CachingConnectionFactory player = RabbitTestBroker.connect(RABBITMQ, RabbitTestBroker.PLAYER);
        try {
            RabbitAdmin admin = new RabbitAdmin(player);
            assertThatThrownBy(() -> admin.declareExchange(new TopicExchange(RabbitMQConfig.PLAYER_EVENTS_EXCHANGE)))
                    .isInstanceOf(AmqpException.class)
                    .hasStackTraceContaining("ACCESS_REFUSED");
            assertThat(admin.deleteExchange(RabbitMQConfig.PLAYER_EVENTS_EXCHANGE)).isFalse();
        } finally {
            player.destroy();
        }
    }
}
