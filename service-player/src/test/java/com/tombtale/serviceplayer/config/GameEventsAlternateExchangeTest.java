package com.tombtale.serviceplayer.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rabbitmq.client.ShutdownSignalException;
import com.tombtale.serviceplayer.dto.event.ProgressReportedPayload;
import com.tombtale.serviceplayer.support.RabbitTestBroker;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.testcontainers.rabbitmq.RabbitMQContainer;

/**
 * The broker definitions in {@code infrastructure/rabbitmq} keep a game event that no queue binds, and only the game
 * server's user publishes there, only progress reports. The test loads those same files.
 */
class GameEventsAlternateExchangeTest {

    private static final String UNROUTED_QUEUE = "game.events.unrouted";
    private static final long RECEIVE_TIMEOUT_MILLIS = 5_000L;

    static final RabbitMQContainer RABBITMQ = RabbitTestBroker.start();

    private static final CachingConnectionFactory ADMIN = RabbitTestBroker.connectAsAdmin(RABBITMQ);

    @AfterAll
    static void closeConnection() {
        ADMIN.destroy();
    }

    /** With player's queue off game.events, the game server's report is confirmed and waits in the unrouted queue. */
    @Test
    void theGameServersReportLandsInTheUnroutedQueue() {
        new RabbitAdmin(ADMIN).removeBinding(new Binding(RabbitMQConfig.PROGRESS_REPORTED_QUEUE, Binding.DestinationType.QUEUE,
                RabbitMQConfig.GAME_EVENTS_EXCHANGE, ProgressReportedPayload.EVENT_TYPE, null));
        RabbitTestBroker.publishAs(RABBITMQ, RabbitTestBroker.GAME_SERVER, RabbitMQConfig.GAME_EVENTS_EXCHANGE,
                ProgressReportedPayload.EVENT_TYPE);

        Message message = new RabbitTemplate(ADMIN).receive(UNROUTED_QUEUE, RECEIVE_TIMEOUT_MILLIS);
        assertThat(message).isNotNull();
        assertThat(message.getMessageProperties().getReceivedRoutingKey()).isEqualTo(ProgressReportedPayload.EVENT_TYPE);
    }

    /** The game server's user publishes no other key to game.events. */
    @Test
    void theGameServerPublishesNoOtherKey() {
        assertThatThrownBy(() -> RabbitTestBroker.publishAs(RABBITMQ, RabbitTestBroker.GAME_SERVER,
                RabbitMQConfig.GAME_EVENTS_EXCHANGE, "character.levels-changed"))
                .isInstanceOfAny(AmqpException.class, ShutdownSignalException.class)
                .hasStackTraceContaining("ACCESS_REFUSED");
    }

    /** No service's user publishes to game.events, so none can forge a progress report. */
    @ParameterizedTest
    @ValueSource(strings = {RabbitTestBroker.PLAYER, RabbitTestBroker.COMMERCE, RabbitTestBroker.INVENTORY,
            RabbitTestBroker.AUDIT})
    void noServicePublishesGameEvents(String user) {
        assertThatThrownBy(() -> RabbitTestBroker.publishAs(RABBITMQ, user, RabbitMQConfig.GAME_EVENTS_EXCHANGE,
                ProgressReportedPayload.EVENT_TYPE))
                .isInstanceOfAny(AmqpException.class, ShutdownSignalException.class)
                .hasStackTraceContaining("ACCESS_REFUSED");
    }

    /** No user may declare or delete game.events: definitions.json declares it. */
    @ParameterizedTest
    @ValueSource(strings = {RabbitTestBroker.PLAYER, RabbitTestBroker.COMMERCE, RabbitTestBroker.INVENTORY,
            RabbitTestBroker.AUDIT, RabbitTestBroker.GAME_SERVER})
    void noUserDeclaresOrDeletesTheExchange(String user) {
        CachingConnectionFactory factory = RabbitTestBroker.connect(RABBITMQ, user);
        try {
            RabbitAdmin admin = new RabbitAdmin(factory);
            assertThatThrownBy(() -> admin.declareExchange(new TopicExchange(RabbitMQConfig.GAME_EVENTS_EXCHANGE)))
                    .isInstanceOf(AmqpException.class)
                    .hasStackTraceContaining("ACCESS_REFUSED");
            assertThat(admin.deleteExchange(RabbitMQConfig.GAME_EVENTS_EXCHANGE)).isFalse();
        } finally {
            factory.destroy();
        }
    }
}
