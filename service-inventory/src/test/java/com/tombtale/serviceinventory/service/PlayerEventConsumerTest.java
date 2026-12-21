package com.tombtale.serviceinventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.assertj.core.groups.Tuple;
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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.rabbitmq.RabbitMQContainer;

import com.tombtale.commons.audit.SystemActor;
import com.tombtale.commons.support.RabbitTestBroker;
import com.tombtale.serviceinventory.config.RabbitMQConfig;
import com.tombtale.serviceinventory.domain.CoinReason;
import com.tombtale.serviceinventory.domain.EquipmentSlot;
import com.tombtale.serviceinventory.domain.ItemType;
import com.tombtale.serviceinventory.domain.Rarity;
import com.tombtale.serviceinventory.domain.WeaponType;
import com.tombtale.serviceinventory.dto.event.PlayerCreatedPayload;
import com.tombtale.serviceinventory.entity.CharacterInventory;
import com.tombtale.serviceinventory.entity.CoinHistory;
import com.tombtale.serviceinventory.entity.ItemInstance;
import com.tombtale.serviceinventory.entity.ItemTemplate;
import com.tombtale.serviceinventory.repository.CharacterInventoryRepository;
import com.tombtale.serviceinventory.repository.CoinHistoryRepository;
import com.tombtale.serviceinventory.repository.ItemInstanceRepository;
import com.tombtale.serviceinventory.repository.ItemTemplateRepository;
import com.tombtale.serviceinventory.support.ItemTemplates;
import com.tombtale.serviceinventory.support.PostgresTestBase;

/**
 * {@code player.created} in through a real broker, with the real auditor.
 */
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.auto-startup=true")
@ActiveProfiles("test")
// One test per delivery case, plus the broker's two hooks, the catalog's and the outfit's.
@SuppressWarnings({"PMD.TooManyMethods", "PMD.CouplingBetweenObjects"})
class PlayerEventConsumerTest extends PostgresTestBase {

    private static final long DELIVERY_TIMEOUT_MILLIS = 10_000L;
    /** game-rules.yml's starting outfit. */
    private static final String CLUB = "CLUB_WOOD";
    private static final String SMOCK = "SMOCK_HEMP";

    static final RabbitMQContainer RABBITMQ = RabbitTestBroker.start();

    /** Events come from service-player's user, as in production. */
    private static final CachingConnectionFactory PRODUCER = RabbitTestBroker.connect(RABBITMQ, RabbitTestBroker.PLAYER);

    private final RabbitTemplate servicePlayer = new RabbitTemplate(PRODUCER);

    private final UUID player = UUID.randomUUID();
    private final UUID character = UUID.randomUUID();

    @Value("${game-rules.starting-coins}")
    private long startingCoins;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private RabbitListenerTestHarness harness;

    @Autowired
    private AmqpAdmin amqpAdmin;

    @Autowired
    private CharacterInventoryRepository characterInventoryRepository;

    @Autowired
    private CoinHistoryRepository coinHistoryRepository;

    @Autowired
    private ItemInstanceRepository itemInstanceRepository;

    @Autowired
    private ItemTemplateRepository itemTemplateRepository;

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
        PlayerEventConsumer consumerSpy = harness.getSpy(PlayerEventConsumer.LISTENER_ID);
        Mockito.reset(consumerSpy);
        amqpAdmin.purgeQueue(RabbitMQConfig.PLAYER_CREATED_DLQ, false);
        itemInstanceRepository.deleteAllInBatch();
        coinHistoryRepository.deleteAllInBatch();
        characterInventoryRepository.deleteAllInBatch();
        itemTemplateRepository.deleteAllInBatch();
    }

    @Test
    void aNewCharacterStartsWithItsCoinsAndTheirHistory() throws InterruptedException {
        send(playerCreated(character));

        assertThat(nextInvocation().getThrowable()).isNull();
        UUID consumer = SystemActor.INVENTORY_PLAYER_EVENT_CONSUMER.actorId();
        List<CharacterInventory> inventories = inventories();
        assertThat(inventories).hasSize(1);
        CharacterInventory inventory = inventories.getFirst();
        assertThat(inventory.getPlayerId()).isEqualTo(player);
        assertThat(inventory.getCoins()).isEqualTo(startingCoins);
        assertThat(inventory.getCreatedBy()).isEqualTo(consumer);

        List<CoinHistory> history = history();
        assertThat(history).hasSize(1);
        CoinHistory startingCoinsRow = history.getFirst();
        assertThat(startingCoinsRow.getCharacterInventory().getId()).isEqualTo(inventory.getId());
        assertThat(startingCoinsRow.getAmount()).isEqualTo(startingCoins);
        assertThat(startingCoinsRow.getReason()).isEqualTo(CoinReason.STARTING_COINS);
        assertThat(startingCoinsRow.getCreatedBy()).isEqualTo(consumer);
    }

    /** The club goes in the main hand and the smock on the chest, each a gray copy with no lines. */
    @Test
    void aNewCharacterStartsWearingTheOutfit() throws InterruptedException {
        addTemplates(aClub().build(), aSmock().build());

        send(playerCreated(character));

        assertThat(nextInvocation().getThrowable()).isNull();
        List<ItemInstance> items = items();
        assertThat(items)
                .extracting(item -> item.getTemplate().getCode(), ItemInstance::getEquipmentSlot)
                .containsExactlyInAnyOrder(Tuple.tuple(CLUB, EquipmentSlot.MAIN_HAND), Tuple.tuple(SMOCK, EquipmentSlot.CHEST));
        assertThat(items).allSatisfy(item -> {
            assertThat(item.getRarity()).isEqualTo(Rarity.GRAY);
            assertThat(item.getBonus()).isEmpty();
            assertThat(item.getQuantity()).isEqualTo(ItemType.EQUIPMENT_STACK_SIZE);
            assertThat(item.getBagPosition()).isNull();
            assertThat(item.getCreatedBy()).isEqualTo(SystemActor.INVENTORY_PLAYER_EVENT_CONSUMER.actorId());
        });
    }

    @Test
    void aRedeliveredEventAddsNothing() throws InterruptedException {
        addTemplates(aClub().build(), aSmock().build());

        send(playerCreated(character));
        send(playerCreated(character));

        assertThat(nextInvocation().getThrowable()).isNull();
        assertThat(nextInvocation().getThrowable()).isNull();
        assertThat(inventories()).singleElement()
                .extracting(CharacterInventory::getCoins).isEqualTo(startingCoins);
        assertThat(history()).hasSize(1);
        assertThat(items()).hasSize(2);
    }

    /** A missing club and a retired smock are skipped, and the character still gets its coins. */
    @Test
    void aMissingOrRetiredCodeIsSkipped() throws InterruptedException {
        addTemplates(aSmock().retired(true).build());

        send(playerCreated(character));

        assertThat(nextInvocation().getThrowable()).isNull();
        assertThat(inventories()).singleElement()
                .extracting(CharacterInventory::getCoins).isEqualTo(startingCoins);
        assertThat(items()).isEmpty();
    }

    /** A club above level 1 and a smock that is jewelry, which is never gray, are skipped. */
    @Test
    void aTemplateANewCharacterCantWearIsSkipped() throws InterruptedException {
        addTemplates(aClub().minLevel(2).build(), ItemTemplates.aTemplate(SMOCK).build());

        send(playerCreated(character));

        assertThat(nextInvocation().getThrowable()).isNull();
        assertThat(inventories()).hasSize(1);
        assertThat(items()).isEmpty();
    }

    @Test
    void anEventWithNoCharacterGoesToTheDlqAtOnce() {
        PlayerEventConsumer consumerSpy = harness.getSpy(PlayerEventConsumer.LISTENER_ID);

        send(playerCreated(null));

        assertThat(rabbitTemplate.receive(RabbitMQConfig.PLAYER_CREATED_DLQ, DELIVERY_TIMEOUT_MILLIS)).isNotNull();
        verify(consumerSpy, never()).onPlayerCreated(any());
    }

    private ItemTemplate.ItemTemplateBuilder<?, ?> aClub() {
        return ItemTemplates.aTemplate(CLUB).itemType(ItemType.ONE_HANDED_WEAPON).weaponType(WeaponType.ONE_HANDED_MELEE);
    }

    private ItemTemplate.ItemTemplateBuilder<?, ?> aSmock() {
        return ItemTemplates.aTemplate(SMOCK).itemType(ItemType.ARMOR);
    }

    /** The portal writes the catalog, so any author will do. */
    private void addTemplates(ItemTemplate... templates) {
        SystemActor.INVENTORY_PLAYER_EVENT_CONSUMER.run(() -> itemTemplateRepository.saveAll(List.of(templates)));
    }

    private void send(Message message) {
        servicePlayer.send(RabbitMQConfig.PLAYER_EVENTS_EXCHANGE, PlayerCreatedPayload.EVENT_TYPE, message);
    }

    /** A {@code player.created} as service-player sends it, for this test's player. */
    private Message playerCreated(UUID characterPublicId) {
        String characterJson = characterPublicId == null ? "null" : "\"" + characterPublicId + "\"";
        String json = """
                {
                    "eventId": "%s",
                    "eventType": "player.created",
                    "eventVersion": 1,
                    "occurredAt": "2026-11-04T10:15:30Z",
                    "producer": "service-player",
                    "data": {
                        "playerPublicId": "%s",
                        "characterPublicId": %s
                    }
                }
                """.formatted(UUID.randomUUID(), player, characterJson);
        return MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .build();
    }

    private InvocationData nextInvocation() throws InterruptedException {
        InvocationData data = harness.getNextInvocationDataFor(
                PlayerEventConsumer.LISTENER_ID, DELIVERY_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        assertThat(data).as("the consumer received the event").isNotNull();
        return data;
    }

    private List<CharacterInventory> inventories() {
        return characterInventoryRepository.findAll().stream()
                .filter(inventory -> character.equals(inventory.getPublicId()))
                .toList();
    }

    private List<ItemInstance> items() {
        return characterInventoryRepository.findByPublicId(character)
                .map(itemInstanceRepository::findByCharacterInventory)
                .orElseThrow();
    }

    /** The starting coins name the character as their reference. */
    private List<CoinHistory> history() {
        return coinHistoryRepository.findAll().stream()
                .filter(row -> character.equals(row.getReference()))
                .toList();
    }
}
