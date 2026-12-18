package com.tombtale.commons.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.TimeoutException;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.support.RabbitExceptionTranslator;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.MountableFile;

import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;

/**
 * A broker set up from {@code infrastructure/rabbitmq} as compose sets it up, with every user. Each test class
 * starts its own, so no context that another class cached consumes its messages.
 * The services get this class through the test jar.
 */
public final class RabbitTestBroker {

    public static final String PLAYER = "service_player";
    public static final String COMMERCE = "service_commerce";
    public static final String INVENTORY = "service_inventory";
    public static final String AUDIT = "service_audit";
    public static final String GAME_SERVER = "game_server";

    private static final String PASSWORD = "test-pass";
    private static final String DEFINITIONS = "/tmp/definitions.json";
    private static final String ADD_USERS = "/tmp/add-users.sh";
    private static final long CONFIRM_TIMEOUT_MILLIS = 5_000L;

    private RabbitTestBroker() {
    }

    /** Starts a broker, loads the definitions and adds the users, as the compose hook does. */
    public static RabbitMQContainer start() {
        RabbitMQContainer broker = new RabbitMQContainer("rabbitmq:3.13-management-alpine")
                .withCopyFileToContainer(
                        MountableFile.forHostPath("../infrastructure/rabbitmq/definitions.json"), DEFINITIONS)
                .withCopyFileToContainer(
                        MountableFile.forHostPath("../infrastructure/rabbitmq/add-users.sh"), ADD_USERS)
                .withEnv("GAME_SERVER_RABBITMQ_USER", GAME_SERVER)
                .withEnv("GAME_SERVER_RABBITMQ_PASSWORD", PASSWORD);
        Map.of("PLAYER", PLAYER, "COMMERCE", COMMERCE, "INVENTORY", INVENTORY, "AUDIT", AUDIT).forEach((service, user) -> {
            broker.withEnv("RABBITMQ_" + service + "_USER", user);
            broker.withEnv("RABBITMQ_" + service + "_PASSWORD", PASSWORD);
        });
        broker.start();
        run(broker, "rabbitmqctl", "import_definitions", DEFINITIONS);
        run(broker, "sh", ADD_USERS);
        return broker;
    }

    /** Points the application at the broker as the given user. */
    public static void signInAs(DynamicPropertyRegistry registry, RabbitMQContainer broker, String user) {
        registry.add("spring.rabbitmq.host", broker::getHost);
        registry.add("spring.rabbitmq.port", broker::getAmqpPort);
        registry.add("spring.rabbitmq.username", () -> user);
        registry.add("spring.rabbitmq.password", () -> PASSWORD);
    }

    /** A connection as the given user. The caller destroys it. */
    public static CachingConnectionFactory connect(RabbitMQContainer broker, String user) {
        CachingConnectionFactory factory = new CachingConnectionFactory(broker.getHost(), broker.getAmqpPort());
        factory.setUsername(user);
        factory.setPassword(PASSWORD);
        return factory;
    }

    /** A connection as the administrator, who reads what no service may. The caller destroys it. */
    public static CachingConnectionFactory connectAsAdmin(RabbitMQContainer broker) {
        CachingConnectionFactory factory = connect(broker, broker.getAdminUsername());
        factory.setPassword(broker.getAdminPassword());
        return factory;
    }

    /** Takes audit's queue off the exchange. It binds every key, so until then no event goes unrouted. */
    public static void unbindAudit(CachingConnectionFactory admin, String exchange) {
        new RabbitAdmin(admin).removeBinding(new Binding("audit.events", Binding.DestinationType.QUEUE, exchange, "#", null));
    }

    /**
     * Sends one message as the user and waits for the broker's confirm, so a refused publish throws here. A bare client
     * channel, because Spring's cached one reopens unseen when the refusal closes it before the wait starts.
     */
    @SuppressWarnings("PMD.DoNotUseThreads") // only to keep the interrupt
    public static void publishAs(RabbitMQContainer broker, String user, String exchange, String routingKey) {
        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost(broker.getHost());
        factory.setPort(broker.getAmqpPort());
        factory.setUsername(user);
        factory.setPassword(PASSWORD);
        try (Connection connection = factory.newConnection(); Channel channel = connection.createChannel()) {
            channel.confirmSelect();
            channel.basicPublish(exchange, routingKey, null, "event".getBytes(StandardCharsets.UTF_8));
            channel.waitForConfirmsOrDie(CONFIRM_TIMEOUT_MILLIS);
        } catch (IOException | TimeoutException e) {
            throw RabbitExceptionTranslator.convertRabbitAccessException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("PMD.DoNotUseThreads") // only to keep the interrupt
    private static void run(RabbitMQContainer broker, String... command) {
        try {
            ExecResult result = broker.execInContainer(command);
            assertThat(result.getExitCode()).as(result.getStderr()).isZero();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
