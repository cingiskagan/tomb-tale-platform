package com.tombtale.serviceplayer.service;

import com.tombtale.commons.audit.SystemActor;
import com.tombtale.commons.outbox.OutboxEventRepository;
import com.tombtale.commons.security.PublicIdClaim;
import com.tombtale.serviceplayer.config.RabbitMQConfig;
import com.tombtale.serviceplayer.dto.event.ProgressReportedPayload;
import com.tombtale.serviceplayer.entity.GameCharacter;
import com.tombtale.serviceplayer.repository.PlayerRepository;
import com.tombtale.serviceplayer.support.PostgresTestBase;
import com.tombtale.serviceplayer.support.RabbitTestBroker;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.test.RabbitListenerTest;
import org.springframework.amqp.rabbit.test.RabbitListenerTestHarness;
import org.springframework.amqp.rabbit.test.RabbitListenerTestHarness.InvocationData;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.rabbitmq.RabbitMQContainer;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * {@code character.progress-reported} in through a real broker, as the game server sends it, with the real auditor.
 */
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.auto-startup=true")
@ActiveProfiles("test")
// One test per delivery case, plus the broker's two hooks.
@SuppressWarnings("PMD.TooManyMethods")
class ProgressReportConsumerTest extends PostgresTestBase {

    private static final long DELIVERY_TIMEOUT_MILLIS = 10_000L;
    private static final long GAIN = 120L;

    static final RabbitMQContainer RABBITMQ = RabbitTestBroker.start();

    /** Reports come from the game server's user, as in production. */
    private static final CachingConnectionFactory PRODUCER = RabbitTestBroker.connect(RABBITMQ, RabbitTestBroker.GAME_SERVER);

    private final RabbitTemplate gameServer = new RabbitTemplate(PRODUCER);

    private final UUID playerPublicId = UUID.randomUUID();
    private UUID characterPublicId;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private RabbitListenerTestHarness harness;

    @Autowired
    private AmqpAdmin amqpAdmin;

    @Autowired
    private PlayerService playerService;

    @Autowired
    private PlayerRepository playerRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @AfterAll
    static void closeProducer() {
        PRODUCER.destroy();
    }

    /** The service signs in as its own user, so a right that user lacks fails here. */
    @DynamicPropertySource
    static void signInAsTheService(DynamicPropertyRegistry registry) {
        RabbitTestBroker.signInAs(registry, RABBITMQ, RabbitTestBroker.PLAYER);
    }

    @TestConfiguration
    @RabbitListenerTest(spy = true, capture = true)
    static class ListenerHarness {
    }

    /** The player signs in with their own token, which the listener's thread never sees. */
    @BeforeEach
    void aPlayerWithOneCharacter() {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(Jwt.withTokenValue("token")
                .header("alg", "none").claim(PublicIdClaim.CLAIM, playerPublicId.toString()).build(), List.of()));
        try {
            characterPublicId = playerService.getOrCreatePlayer(playerPublicId, "iam-" + playerPublicId)
                    .characters().getFirst().publicId();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    /** The spy and the harness keep counting across tests, so each test starts with no invocations. */
    @AfterEach
    void removeCommittedRows() throws InterruptedException {
        Mockito.reset(harness.<ProgressReportConsumer>getSpy(ProgressReportConsumer.LISTENER_ID));
        InvocationData unread;
        do {
            unread = harness.getNextInvocationDataFor(ProgressReportConsumer.LISTENER_ID, 0, TimeUnit.MILLISECONDS);
        } while (unread != null);
        amqpAdmin.purgeQueue(RabbitMQConfig.PROGRESS_REPORTED_DLQ, false);
        outboxEventRepository.deleteAll(outboxEventRepository.findAll().stream()
                .filter(event -> event.getAggregateId().equals(playerPublicId)
                        || event.getAggregateId().equals(characterPublicId))
                .toList());
        playerRepository.findByPublicIdWithCharacters(playerPublicId).ifPresent(playerRepository::delete);
    }

    /** A raw JSON report with no Spring type headers is applied, and its rows name the report consumer. */
    @Test
    void aReportFromTheGameServerIsAppliedAsTheReportConsumer() throws InterruptedException {
        send(report(characterPublicId, 2));

        assertThat(nextInvocation().getThrowable()).isNull();
        UUID consumer = SystemActor.PLAYER_PROGRESS_REPORT_CONSUMER.actorId();
        GameCharacter character = playerRepository.findByPublicIdWithCharacters(playerPublicId).orElseThrow()
                .getCharacters().getFirst();
        assertThat(character.getUpdatedBy()).isEqualTo(consumer);
        assertThat(character.getProgress()).singleElement().satisfies(row -> {
            assertThat(row.getCode()).isEqualTo("STAFF");
            assertThat(row.getExperiencePoints()).isEqualTo(GAIN);
            assertThat(row.getLevel()).isEqualTo(2);
            assertThat(row.getCreatedBy()).isEqualTo(consumer);
            assertThat(row.getUpdatedBy()).isEqualTo(consumer);
        });
    }

    /** A broken report goes to the DLQ after one try, and nothing is written. */
    @Test
    void aBrokenReportGoesToTheDlqAtOnce() {
        send(report(characterPublicId, 0));

        assertDeadLetteredAfterOneTry();
        assertThat(playerRepository.findByPublicIdWithCharacters(playerPublicId).orElseThrow()
                .getCharacters().getFirst().getProgress()).isEmpty();
    }

    /** A report for a character service-player never made goes to the DLQ after one try. */
    @Test
    void aReportForAnUnknownCharacterGoesToTheDlqAtOnce() {
        send(report(UUID.randomUUID(), 2));

        assertDeadLetteredAfterOneTry();
    }

    /** Receiving from the DLQ waits for every try, so one invocation by then means no retry. */
    private void assertDeadLetteredAfterOneTry() {
        assertThat(rabbitTemplate.receive(RabbitMQConfig.PROGRESS_REPORTED_DLQ, DELIVERY_TIMEOUT_MILLIS)).isNotNull();
        verify(harness.<ProgressReportConsumer>getSpy(ProgressReportConsumer.LISTENER_ID), times(1))
                .onProgressReported(any());
    }

    private void send(Message message) {
        gameServer.send(RabbitMQConfig.GAME_EVENTS_EXCHANGE, ProgressReportedPayload.EVENT_TYPE, message);
    }

    /** A report as the game server sends it: JSON, persistent, and no Spring type headers. */
    private Message report(UUID character, int level) {
        String json = """
                {
                    "eventId": "%s",
                    "eventType": "character.progress-reported",
                    "eventVersion": 1,
                    "occurredAt": "2026-12-16T10:15:30Z",
                    "producer": "game-server",
                    "data": {
                        "playerPublicId": "%s",
                        "characterPublicId": "%s",
                        "sessionId": "%s",
                        "reportNumber": 1,
                        "gains": [ { "kind": "WEAPON_TYPE", "code": "STAFF", "experiencePoints": %d, "level": %d } ]
                    }
                }
                """.formatted(UUID.randomUUID(), playerPublicId, character, UUID.randomUUID(), GAIN, level);
        return MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .build();
    }

    private InvocationData nextInvocation() throws InterruptedException {
        InvocationData data = harness.getNextInvocationDataFor(
                ProgressReportConsumer.LISTENER_ID, DELIVERY_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        assertThat(data).as("the consumer received the report").isNotNull();
        return data;
    }
}
