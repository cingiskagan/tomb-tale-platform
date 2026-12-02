package com.tombtale.serviceinventory.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.MountableFile;

import java.util.UUID;

/**
 * The broker definitions in {@code infrastructure/rabbitmq} keep an item event that no queue binds, and the game
 * server's user declares only its own queues. The test loads those same files, so a change that breaks either fails.
 */
class ItemEventsAlternateExchangeTest {

    private static final String DEFINITIONS = "/tmp/definitions.json";
    private static final String ADD_USER = "/tmp/add-game-server-user.sh";
    private static final String INVENTORY_CHANGED = "inventory.changed";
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
            RabbitTemplate platform = new RabbitTemplate(connectionFactory);
            platform.convertAndSend(RabbitMQConfig.ITEM_EVENTS_EXCHANGE, "item-template.updated", "catalog");
            platform.convertAndSend(RabbitMQConfig.ITEM_EVENTS_EXCHANGE, INVENTORY_CHANGED, "change");

            Message message = new RabbitTemplate(gameServer).receive(queue, RECEIVE_TIMEOUT_MILLIS);
            assertThat(message).isNotNull();
            assertThat(message.getMessageProperties().getReceivedRoutingKey()).isEqualTo(INVENTORY_CHANGED);
            assertThat(new RabbitTemplate(gameServer).receive(queue)).isNull();
        } finally {
            gameServer.destroy();
        }
        assertThat(new RabbitAdmin(connectionFactory).getQueueProperties(queue)).isNull();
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

    private static CachingConnectionFactory gameServerConnection() {
        CachingConnectionFactory factory = new CachingConnectionFactory(RABBITMQ.getHost(), RABBITMQ.getAmqpPort());
        factory.setUsername(GAME_SERVER_USER);
        factory.setPassword(GAME_SERVER_PASSWORD);
        return factory;
    }
}
