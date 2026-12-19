package com.tombtale.serviceinventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.test.RabbitListenerTest;
import org.springframework.amqp.rabbit.test.RabbitListenerTestHarness;
import org.springframework.amqp.rabbit.test.RabbitListenerTestHarness.InvocationData;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.rabbitmq.RabbitMQContainer;

import com.tombtale.commons.audit.SystemActor;
import com.tombtale.commons.support.RabbitTestBroker;
import com.tombtale.serviceinventory.config.RabbitMQConfig;
import com.tombtale.serviceinventory.domain.WeaponType;
import com.tombtale.serviceinventory.dto.event.CharacterLevelsChangedPayload;
import com.tombtale.serviceinventory.entity.CharacterInventory;
import com.tombtale.serviceinventory.exception.CharacterNotFoundException;
import com.tombtale.serviceinventory.repository.CharacterInventoryRepository;
import com.tombtale.serviceinventory.support.PostgresTestBase;

/**
 * {@code character.levels-changed} in through a real broker, with the real auditor.
 */
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.auto-startup=true")
@ActiveProfiles("test")
// One test per delivery case, plus the broker's hooks and helpers.
@SuppressWarnings("PMD.TooManyMethods")
class CharacterLevelsEventConsumerTest extends PostgresTestBase {

    private static final long DELIVERY_TIMEOUT_MILLIS = 10_000L;
    private static final String STAFF_CODE = "STAFF";
    private static final int KEPT_LEVEL = 6;
    private static final int IGNORED_LEVEL = 9;
    private static final int MELEE_LEVEL = 4;
    private static final int CHARACTER_LEVEL = 5;
    private static final long KEPT_VERSION = 5L;
    private static final long LATE_VERSION = 4L;
    private static final long NEWER_VERSION = 3L;
    private static final int EVENTS_SENT = 3;
    /** The delivery and the three retries of {@code max-retries} in application.yml. */
    private static final int ATTEMPTS = 4;

    static final RabbitMQContainer RABBITMQ = RabbitTestBroker.start();

    /** Events come from service-player's user, as in production. */
    private static final CachingConnectionFactory PRODUCER = RabbitTestBroker.connect(RABBITMQ, RabbitTestBroker.PLAYER);

    private final RabbitTemplate servicePlayer = new RabbitTemplate(PRODUCER);

    private final UUID player = UUID.randomUUID();
    private final UUID character = UUID.randomUUID();

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private RabbitListenerTestHarness harness;

    @Autowired
    private AmqpAdmin amqpAdmin;

    @Autowired
    private CharacterInventoryRepository characterInventoryRepository;

    @AfterAll
    static void closeProducer() {
        PRODUCER.destroy();
    }

    /** The service signs in as its own user, so a right that user lacks fails here. */
    @DynamicPropertySource
    static void signInAsTheService(DynamicPropertyRegistry registry) {
        RabbitTestBroker.signInAs(registry, RABBITMQ, RabbitTestBroker.INVENTORY);
    }

    @TestConfiguration
    @RabbitListenerTest(spy = true, capture = true)
    static class ListenerHarness {
    }

    /** The spy keeps counting across tests, so it starts each test with no invocations. */
    @AfterEach
    void removeCommittedRows() {
        CharacterLevelsEventConsumer consumerSpy = harness.getSpy(CharacterLevelsEventConsumer.LISTENER_ID);
        Mockito.reset(consumerSpy);
        amqpAdmin.purgeQueue(RabbitMQConfig.CHARACTER_LEVELS_DLQ, false);
        characterInventoryRepository.deleteAllInBatch();
    }

    /** Proves a new character is level 1 in every weapon type and as a character, at version 0. */
    @Test
    void aNewCharacterStartsAtLevelOneEverywhere() {
        CharacterInventory inventory = createInventory();

        CharacterInventory saved = characterInventoryRepository.findByPublicId(inventory.getPublicId()).orElseThrow();
        assertThat(saved.getCharacterLevel()).isEqualTo(1);
        assertThat(saved.getLevelsVersion()).isZero();
        for (WeaponType type : WeaponType.values()) {
            assertThat(saved.levelOf(type)).isEqualTo(1);
        }
    }

    /** Proves a newer event is applied, and a code inventory doesn't know does not break it. */
    @Test
    void aNewerEventIsApplied() throws InterruptedException {
        createInventory();

        send(levelsChanged(NEWER_VERSION, CHARACTER_LEVEL, "ONE_HANDED_MELEE", MELEE_LEVEL, "FUTURE_WEAPON", 2));

        assertThat(nextInvocation().getThrowable()).isNull();
        CharacterInventory saved = inventory();
        assertThat(saved.levelOf(WeaponType.ONE_HANDED_MELEE)).isEqualTo(MELEE_LEVEL);
        assertThat(saved.levelOf(WeaponType.STAFF)).isEqualTo(1);
        assertThat(saved.getCharacterLevel()).isEqualTo(CHARACTER_LEVEL);
        assertThat(saved.getLevelsVersion()).isEqualTo(NEWER_VERSION);
        assertThat(saved.getUpdatedBy()).isEqualTo(SystemActor.INVENTORY_LEVELS_EVENT_CONSUMER.actorId());
    }

    /** Proves a late event and a redelivered one change nothing. */
    @Test
    void aLateAndARedeliveredEventChangeNothing() throws InterruptedException {
        createInventory();
        send(levelsChanged(KEPT_VERSION, KEPT_LEVEL, STAFF_CODE, KEPT_LEVEL));
        send(levelsChanged(LATE_VERSION, 2, STAFF_CODE, 2));
        send(levelsChanged(KEPT_VERSION, IGNORED_LEVEL, STAFF_CODE, IGNORED_LEVEL));

        for (int i = 0; i < EVENTS_SENT; i++) {
            assertThat(nextInvocation().getThrowable()).isNull();
        }
        CharacterInventory saved = inventory();
        assertThat(saved.levelOf(WeaponType.STAFF)).isEqualTo(KEPT_LEVEL);
        assertThat(saved.getCharacterLevel()).isEqualTo(KEPT_LEVEL);
        assertThat(saved.getLevelsVersion()).isEqualTo(KEPT_VERSION);
    }

    /** Proves an event for a character inventory doesn't know is retried three times, then waits in the DLQ. */
    @Test
    void anUnknownCharacterIsRetriedThenLandsInTheDlq() throws InterruptedException {
        send(levelsChanged(1, 2, STAFF_CODE, 2));

        assertThat(rabbitTemplate.receive(RabbitMQConfig.CHARACTER_LEVELS_DLQ, DELIVERY_TIMEOUT_MILLIS)).isNotNull();
        // Reading every attempt also leaves none for the next test, because the harness keeps them.
        for (int i = 0; i < ATTEMPTS; i++) {
            assertThat(nextInvocation().getThrowable()).isInstanceOf(CharacterNotFoundException.class);
        }
        CharacterLevelsEventConsumer consumerSpy = harness.getSpy(CharacterLevelsEventConsumer.LISTENER_ID);
        verify(consumerSpy, times(ATTEMPTS)).onLevelsChanged(any());
    }

    private CharacterInventory createInventory() {
        return SystemActor.INVENTORY_PLAYER_EVENT_CONSUMER.run(() -> characterInventoryRepository.save(
                CharacterInventory.builder().publicId(character).playerId(player).coins(0L).build()));
    }

    private CharacterInventory inventory() {
        return characterInventoryRepository.findByPublicId(character).orElseThrow();
    }

    private void send(Message message) {
        servicePlayer.send(RabbitMQConfig.PLAYER_EVENTS_EXCHANGE, CharacterLevelsChangedPayload.EVENT_TYPE, message);
    }

    /** A {@code character.levels-changed} as service-player sends it, with weapon levels as code, level pairs. */
    private Message levelsChanged(long version, int characterLevel, Object... weaponLevelPairs) {
        StringBuilder weapons = new StringBuilder();
        for (int i = 0; i < weaponLevelPairs.length; i += 2) {
            weapons.append(i == 0 ? "" : ",").append('"').append(weaponLevelPairs[i]).append("\": ")
                    .append(weaponLevelPairs[i + 1]);
        }
        String json = """
                {
                    "eventId": "%s",
                    "eventType": "character.levels-changed",
                    "eventVersion": 1,
                    "occurredAt": "2026-12-19T10:15:30Z",
                    "producer": "service-player",
                    "data": {
                        "characterPublicId": "%s",
                        "playerPublicId": "%s",
                        "weaponLevels": {%s},
                        "characterLevel": %d,
                        "version": %d
                    }
                }
                """.formatted(UUID.randomUUID(), character, player, weapons, characterLevel, version);
        return MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .build();
    }

    private InvocationData nextInvocation() throws InterruptedException {
        InvocationData data = harness.getNextInvocationDataFor(
                CharacterLevelsEventConsumer.LISTENER_ID, DELIVERY_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        assertThat(data).as("the consumer received the event").isNotNull();
        return data;
    }
}
