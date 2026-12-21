package com.tombtale.serviceinventory.service;

import com.tombtale.commons.audit.SystemActor;
import com.tombtale.commons.support.RabbitTestBroker;
import com.tombtale.serviceinventory.config.RabbitMQConfig;
import com.tombtale.serviceinventory.domain.CoinReason;
import com.tombtale.serviceinventory.domain.ItemType;
import com.tombtale.serviceinventory.domain.Rarity;
import com.tombtale.serviceinventory.domain.WeaponType;
import com.tombtale.serviceinventory.dto.event.DropCollectedPayload;
import com.tombtale.serviceinventory.dto.event.DropGrantedPayload;
import com.tombtale.serviceinventory.entity.CharacterInventory;
import com.tombtale.serviceinventory.entity.ItemInstance;
import com.tombtale.serviceinventory.repository.CharacterInventoryRepository;
import com.tombtale.serviceinventory.repository.CoinHistoryRepository;
import com.tombtale.serviceinventory.repository.ItemDropRepository;
import com.tombtale.serviceinventory.repository.ItemInstanceRepository;
import com.tombtale.serviceinventory.repository.ItemTemplateRepository;
import com.tombtale.serviceinventory.support.ItemTemplates;
import com.tombtale.serviceinventory.support.PostgresTestBase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code drop.collected} in and {@code drop.granted} out, through a real broker, with both sides' own users.
 */
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.auto-startup=true")
@ActiveProfiles("test")
// One test per delivery case, plus the broker's hooks.
@SuppressWarnings("PMD.TooManyMethods")
class DropConsumerTest extends PostgresTestBase {

    private static final long RECEIVE_TIMEOUT_MILLIS = 10_000L;
    private static final long COINS = 12L;
    private static final String KNIFE = "KNIFE_BRONZE";
    private static final String RING = "RING_HORN";
    private static final String OLD_CAP = "CAP_OLD";
    private static final String KNIFE_DROP = """
            "itemCode": "KNIFE_BRONZE", "rarity": "BLUE"
            """;

    static final RabbitMQContainer RABBITMQ = RabbitTestBroker.start();

    private static final CachingConnectionFactory GAME_SERVER =
            RabbitTestBroker.connect(RABBITMQ, RabbitTestBroker.GAME_SERVER);
    private static final CachingConnectionFactory ADMIN = RabbitTestBroker.connectAsAdmin(RABBITMQ);

    private final RabbitTemplate gameServer = new RabbitTemplate(GAME_SERVER);
    private final String answers = "game-server." + UUID.randomUUID();
    private final UUID dropId = UUID.randomUUID();

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CharacterInventoryRepository characterInventoryRepository;

    @Autowired
    private ItemTemplateRepository itemTemplateRepository;

    @Autowired
    private ItemInstanceRepository itemInstanceRepository;

    @Autowired
    private ItemDropRepository itemDropRepository;

    @Autowired
    private CoinHistoryRepository coinHistoryRepository;

    private CharacterInventory character;

    @AfterAll
    static void closeConnections() {
        GAME_SERVER.destroy();
        ADMIN.destroy();
    }

    /** The service signs in as its own user, so a right that user lacks fails here. */
    @DynamicPropertySource
    static void signInAsTheService(DynamicPropertyRegistry registry) {
        RabbitTestBroker.signInAs(registry, RABBITMQ, RabbitTestBroker.INVENTORY);
    }

    @BeforeEach
    void aCharacterACatalogAndTheServersQueue() {
        character = SystemActor.GAME_SERVER.run(() -> {
            itemTemplateRepository.save(ItemTemplates.aTemplate(KNIFE)
                    .itemType(ItemType.ONE_HANDED_WEAPON).weaponType(WeaponType.ONE_HANDED_MELEE).build());
            itemTemplateRepository.save(ItemTemplates.aTemplate(RING).build());
            itemTemplateRepository.save(ItemTemplates.aTemplate(OLD_CAP).itemType(ItemType.HELMET).retired(true).build());
            return characterInventoryRepository.save(
                    CharacterInventory.builder().playerId(UUID.randomUUID()).coins(0L).build());
        });
        RabbitAdmin admin = new RabbitAdmin(GAME_SERVER);
        admin.declareQueue(new Queue(answers, false, true, false));
        admin.declareBinding(new Binding(answers, Binding.DestinationType.QUEUE,
                RabbitMQConfig.ITEM_EVENTS_EXCHANGE, DropGrantedPayload.EVENT_TYPE, null));
    }

    @AfterEach
    void removeCommittedRows() {
        new RabbitAdmin(GAME_SERVER).deleteQueue(answers);
        itemDropRepository.deleteAllInBatch();
        itemInstanceRepository.deleteAllInBatch();
        coinHistoryRepository.deleteAllInBatch();
        itemTemplateRepository.deleteAllInBatch();
        characterInventoryRepository.deleteAllInBatch();
    }

    /** A grabbed item lands in the bag with the rarity it showed and a fresh bonus, and the answer names it. */
    @Test
    void aGrabbedItemLandsInTheBagAndIsAnswered() {
        collect(KNIFE_DROP);

        JsonNode answer = nextAnswer();
        ItemInstance item = itemInstanceRepository.findAll().getFirst();
        assertThat(item.getRarity()).isEqualTo(Rarity.BLUE);
        assertThat(item.getBonus()).hasSize(Rarity.BLUE.bonusCount());
        assertThat(item.getBagPosition()).isZero();
        assertThat(item.getCreatedBy()).isEqualTo(SystemActor.INVENTORY_DROP_CONSUMER.actorId());
        assertThat(answer.get("eventType").asString()).isEqualTo(DropGrantedPayload.EVENT_TYPE);
        JsonNode data = answer.get("data");
        assertThat(data.get("dropId").asString()).isEqualTo(dropId.toString());
        assertThat(data.get("characterPublicId").asString()).isEqualTo(character.getPublicId().toString());
        assertThat(data.get("itemPublicId").asString()).isEqualTo(item.getPublicId().toString());
        assertThat(data.get("itemCode").asString()).isEqualTo(KNIFE);
        assertThat(data.get("rarity").asString()).isEqualTo("BLUE");
    }

    /** A repeat gets the first answer again and makes nothing, even when the item was sold in between. */
    @Test
    void aRepeatedDropMakesOneItemEvenAfterItWasSold() {
        collect(KNIFE_DROP);
        JsonNode first = nextAnswer();
        itemInstanceRepository.deleteAllInBatch();

        collect(KNIFE_DROP);

        JsonNode second = nextAnswer();
        assertThat(second.get("eventId")).isEqualTo(first.get("eventId"));
        assertThat(second.get("data")).isEqualTo(first.get("data"));
        assertThat(itemInstanceRepository.count()).isZero();
    }

    /** A kill's coins are paid once for two deliveries, with one history row under the drop's id. */
    @Test
    void coinsArePaidOnce() {
        collect("\"coins\": " + COINS);
        collect("\"coins\": " + COINS);
        // One consumer reads the queue in order, so this answer means both payments are done.
        send(UUID.randomUUID(), character.getPublicId(), KNIFE_DROP);
        nextAnswer();

        assertThat(characterInventoryRepository.findByPublicId(character.getPublicId()).orElseThrow().getCoins())
                .isEqualTo(COINS);
        assertThat(coinHistoryRepository.findAll()).singleElement().satisfies(row -> {
            assertThat(row.getAmount()).isEqualTo(COINS);
            assertThat(row.getReason()).isEqualTo(CoinReason.DROP);
            assertThat(row.getReference()).isEqualTo(dropId);
        });
    }

    /** A drop that breaks a rule waits in the DLQ and gives nothing. */
    @ParameterizedTest
    @ValueSource(strings = {
            "\"itemCode\": \"SWORD_UNKNOWN\", \"rarity\": \"BLUE\"",
            "\"itemCode\": \"CAP_OLD\", \"rarity\": \"BLUE\"",
            "\"itemCode\": \"RING_HORN\", \"rarity\": \"GRAY\"",
            "\"itemCode\": \"KNIFE_BRONZE\"",
            "\"coins\": 5, \"itemCode\": \"KNIFE_BRONZE\", \"rarity\": \"BLUE\"",
            "\"coins\": 0",
            "\"coins\": 10001"
    })
    void aBrokenDropGoesToTheDlq(String drop) {
        collect(drop);

        assertThat(new RabbitTemplate(ADMIN).receive(RabbitMQConfig.DROP_COLLECTED_DLQ, RECEIVE_TIMEOUT_MILLIS))
                .isNotNull();
        assertThat(itemInstanceRepository.count()).isZero();
        assertThat(coinHistoryRepository.count()).isZero();
    }

    /** A drop for a character inventory doesn't know waits in the DLQ too, after its retries. */
    @Test
    void aDropForAnUnknownCharacterGoesToTheDlq() {
        send(dropId, UUID.randomUUID(), KNIFE_DROP);

        assertThat(new RabbitTemplate(ADMIN).receive(RabbitMQConfig.DROP_COLLECTED_DLQ, RECEIVE_TIMEOUT_MILLIS))
                .isNotNull();
        assertThat(itemDropRepository.count()).isZero();
    }

    private void collect(String drop) {
        send(dropId, character.getPublicId(), drop);
    }

    private void send(UUID drop, UUID characterId, String content) {
        String json = """
                {
                    "eventId": "%s",
                    "eventType": "drop.collected",
                    "eventVersion": 1,
                    "occurredAt": "2026-12-22T10:15:30Z",
                    "producer": "game-server",
                    "data": {"dropId": "%s", "characterPublicId": "%s", %s}
                }
                """.formatted(UUID.randomUUID(), drop, characterId, content);
        gameServer.send(RabbitMQConfig.GAME_EVENTS_EXCHANGE, DropCollectedPayload.EVENT_TYPE,
                MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8))
                        .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                        .build());
    }

    private JsonNode nextAnswer() {
        Message message = gameServer.receive(answers, RECEIVE_TIMEOUT_MILLIS);
        assertThat(message).as("inventory answered the drop").isNotNull();
        return objectMapper.readTree(message.getBody());
    }
}
