package com.tombtale.serviceplayer.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rabbitmq.client.ShutdownSignalException;
import com.tombtale.serviceplayer.dto.event.ProgressReportedPayload;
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
 * The broker definitions in {@code infrastructure/rabbitmq} keep a game event that no queue binds, and the game
 * server's user publishes only progress reports there. The test loads those same files.
 */
class GameEventsAlternateExchangeTest {

    private static final String DEFINITIONS = "/tmp/definitions.json";
    private static final String ADD_USER = "/tmp/add-game-server-user.sh";
    private static final String GAME_SERVER_USER = "game_server";
    private static final String GAME_SERVER_PASSWORD = "test-pass";
    private static final String UNROUTED_QUEUE = "game.events.unrouted";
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

    /** Loads the files as compose does, then declares the exchange as service-player does. */
    @BeforeAll
    static void loadDefinitions() throws Exception {
        ExecResult result = RABBITMQ.execInContainer("rabbitmqctl", "import_definitions", DEFINITIONS);
        assertThat(result.getExitCode()).as(result.getStderr()).isZero();
        ExecResult user = RABBITMQ.execInContainer("sh", ADD_USER);
        assertThat(user.getExitCode()).as(user.getStderr()).isZero();

        connectionFactory = new CachingConnectionFactory(RABBITMQ.getHost(), RABBITMQ.getAmqpPort());
        connectionFactory.setUsername(RABBITMQ.getAdminUsername());
        connectionFactory.setPassword(RABBITMQ.getAdminPassword());
        new RabbitAdmin(connectionFactory).declareExchange(new RabbitMQConfig().gameEventsExchange());
    }

    @AfterAll
    static void closeConnection() {
        connectionFactory.destroy();
    }

    /** The game server's report, with no queue bound, is confirmed and waits in the unrouted queue. */
    @Test
    void theGameServersReportLandsInTheUnroutedQueue() {
        CachingConnectionFactory gameServer = gameServerConnection();
        try {
            publishAndConfirm(gameServer, ProgressReportedPayload.EVENT_TYPE);
        } finally {
            gameServer.destroy();
        }

        Message message = new RabbitTemplate(connectionFactory).receive(UNROUTED_QUEUE, RECEIVE_TIMEOUT_MILLIS);
        assertThat(message).isNotNull();
        assertThat(message.getMessageProperties().getReceivedRoutingKey()).isEqualTo(ProgressReportedPayload.EVENT_TYPE);
    }

    /** The game server's user publishes no other key to game.events. */
    @Test
    void theGameServerPublishesNoOtherKey() {
        CachingConnectionFactory gameServer = gameServerConnection();
        try {
            assertThatThrownBy(() -> publishAndConfirm(gameServer, "character.levels-changed"))
                    .isInstanceOfAny(AmqpException.class, ShutdownSignalException.class);
        } finally {
            gameServer.destroy();
        }
    }

    /** The game server's user may neither declare nor delete game.events. */
    @Test
    void theGameServerCannotDeclareOrDeleteTheExchange() {
        CachingConnectionFactory gameServer = gameServerConnection();
        try {
            RabbitAdmin admin = new RabbitAdmin(gameServer);
            assertThatThrownBy(() -> admin.declareExchange(new RabbitMQConfig().gameEventsExchange()))
                    .isInstanceOf(AmqpException.class);
            assertThat(admin.deleteExchange(RabbitMQConfig.GAME_EVENTS_EXCHANGE)).isFalse();
        } finally {
            gameServer.destroy();
        }
    }

    private static void publishAndConfirm(CachingConnectionFactory factory, String routingKey) {
        new RabbitTemplate(factory).invoke(operations -> {
            operations.convertAndSend(RabbitMQConfig.GAME_EVENTS_EXCHANGE, routingKey, "report");
            operations.waitForConfirmsOrDie(RECEIVE_TIMEOUT_MILLIS);
            return null;
        });
    }

    private static CachingConnectionFactory gameServerConnection() {
        CachingConnectionFactory factory = new CachingConnectionFactory(RABBITMQ.getHost(), RABBITMQ.getAmqpPort());
        factory.setUsername(GAME_SERVER_USER);
        factory.setPassword(GAME_SERVER_PASSWORD);
        factory.setPublisherConfirmType(CachingConnectionFactory.ConfirmType.SIMPLE);
        return factory;
    }
}
