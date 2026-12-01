package com.tombtale.serviceinventory.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.MountableFile;

/**
 * The broker definitions in {@code infrastructure/rabbitmq} keep an item event that no queue binds, and give the game
 * server its queue and user. The test loads those same files, so a change to them that breaks either fails here.
 */
class ItemEventsAlternateExchangeTest {

    private static final String DEFINITIONS = "/tmp/definitions.json";
    private static final String ADD_USER = "/tmp/add-game-server-user.sh";
    private static final String GAME_SERVER_QUEUE = "game-server.inventory-changed";
    private static final String GAME_SERVER_USER = "game_server";
    private static final String GAME_SERVER_PASSWORD = "test-pass";
    private static final String UNROUTED_QUEUE = "item.events.unrouted";
    private static final String UNBOUND_ROUTING_KEY = "item.revoked";
    private static final long RECEIVE_TIMEOUT_MILLIS = 5_000L;

    static final RabbitMQContainer RABBITMQ = new RabbitMQContainer("rabbitmq:3.13-management-alpine")
            .withCopyFileToContainer(
                    MountableFile.forHostPath("../infrastructure/rabbitmq/definitions.json"), DEFINITIONS)
            .withCopyFileToContainer(
                    MountableFile.forHostPath("../infrastructure/rabbitmq/add-game-server-user.sh"), ADD_USER)
            .withEnv("GAME_SERVER_RABBITMQ_USER", GAME_SERVER_USER)
            .withEnv("GAME_SERVER_RABBITMQ_PASSWORD", GAME_SERVER_PASSWORD);

    private static CachingConnectionFactory connectionFactory;

    static {
        RABBITMQ.start();
    }

    /** Loads the files as compose does, then declares the exchange as service-inventory does. */
    @BeforeAll
    static void loadDefinitions() throws Exception {
        ExecResult result = RABBITMQ.execInContainer("rabbitmqctl", "import_definitions", DEFINITIONS);
        assertThat(result.getExitCode()).as(result.getStderr()).isZero();
        ExecResult user = RABBITMQ.execInContainer("sh", ADD_USER);
        assertThat(user.getExitCode()).as(user.getStderr()).isZero();

        connectionFactory = new CachingConnectionFactory(RABBITMQ.getHost(), RABBITMQ.getAmqpPort());
        connectionFactory.setUsername(RABBITMQ.getAdminUsername());
        connectionFactory.setPassword(RABBITMQ.getAdminPassword());
        new RabbitAdmin(connectionFactory).declareExchange(new RabbitMQConfig().itemEventsExchange());
    }

    @AfterAll
    static void closeConnection() {
        connectionFactory.destroy();
    }

    @Test
    void anEventThatNoQueueBindsLandsInTheUnroutedQueue() {
        RabbitTemplate rabbitTemplate = new RabbitTemplate(connectionFactory);

        rabbitTemplate.convertAndSend(RabbitMQConfig.ITEM_EVENTS_EXCHANGE, UNBOUND_ROUTING_KEY, "event");

        Message message = rabbitTemplate.receive(UNROUTED_QUEUE, RECEIVE_TIMEOUT_MILLIS);
        assertThat(message).isNotNull();
        assertThat(message.getMessageProperties().getReceivedRoutingKey()).isEqualTo(UNBOUND_ROUTING_KEY);
    }

    /** inventory.changed reaches the game server's queue, and its user reads it there. */
    @Test
    void theGameServerReadsInventoryChangedFromItsQueue() {
        new RabbitTemplate(connectionFactory).convertAndSend(RabbitMQConfig.ITEM_EVENTS_EXCHANGE, "inventory.changed", "event");

        CachingConnectionFactory gameServer = gameServerConnection();
        try {
            Message message = new RabbitTemplate(gameServer).receive(GAME_SERVER_QUEUE, RECEIVE_TIMEOUT_MILLIS);
            assertThat(message).isNotNull();
        } finally {
            gameServer.destroy();
        }
    }

    /** The game server's user reads no other queue. */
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

    private static CachingConnectionFactory gameServerConnection() {
        CachingConnectionFactory factory = new CachingConnectionFactory(RABBITMQ.getHost(), RABBITMQ.getAmqpPort());
        factory.setUsername(GAME_SERVER_USER);
        factory.setPassword(GAME_SERVER_PASSWORD);
        return factory;
    }
}
