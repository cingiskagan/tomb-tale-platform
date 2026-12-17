package com.tombtale.serviceinventory.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.rabbitmq.RabbitMQContainer;

import com.tombtale.commons.audit.SystemActor;
import com.tombtale.commons.security.PublicIdClaim;
import com.tombtale.serviceinventory.domain.ItemType;
import com.tombtale.serviceinventory.config.RabbitMQConfig;
import com.tombtale.serviceinventory.dto.event.PurchaseCreatedPayload;
import com.tombtale.serviceinventory.entity.CharacterInventory;
import com.tombtale.serviceinventory.entity.ItemGrant;
import com.tombtale.serviceinventory.entity.ItemInstance;
import com.tombtale.serviceinventory.repository.CharacterInventoryRepository;
import com.tombtale.serviceinventory.repository.ItemGrantRepository;
import com.tombtale.serviceinventory.repository.ItemInstanceRepository;
import com.tombtale.serviceinventory.repository.ItemTemplateRepository;
import com.tombtale.serviceinventory.support.ItemTemplates;
import com.tombtale.serviceinventory.support.PostgresTestBase;
import com.tombtale.serviceinventory.support.RabbitTestBroker;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * {@code purchase.created} in and the item grant out, through a real broker, with the real auditor.
 * A test queue of commerce's on {@code item.events} stands in for commerce.
 */
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.auto-startup=true")
@ActiveProfiles("test")
// One test per delivery case, plus the broker's two hooks.
@SuppressWarnings("PMD.TooManyMethods")
class PurchaseEventConsumerTest extends PostgresTestBase {

    private static final long RECEIVE_TIMEOUT_MILLIS = 10_000L;
    private static final UUID ADMIN = UUID.fromString("aaaaaaaa-0000-4000-8000-0000000000ad");
    private static final String POTION = "POTION_HEALTH";
    private static final String POISON = "POTION_POISON";
    private static final int POTION_STACK = 10;
    private static final int QUANTITY = 3;

    private static final String EVENT_ID = "eventId";
    private static final String DATA = "data";

    static final RabbitMQContainer RABBITMQ = RabbitTestBroker.start();

    /** Commerce's user sends the purchases and reads the grants, as in production. */
    private static final CachingConnectionFactory PRODUCER = RabbitTestBroker.connect(RABBITMQ, RabbitTestBroker.COMMERCE);

    private final RabbitTemplate serviceCommerce = new RabbitTemplate(PRODUCER);

    private final UUID player = UUID.randomUUID();
    /** Not auto-delete, because a timed receive cancels its consumer, and that would delete the queue. */
    private final Queue itemGrants = QueueBuilder.nonDurable("commerce.test-item-grants." + UUID.randomUUID()).build();

    @Autowired
    private TopicExchange itemEventsExchange;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CharacterInventoryRepository characterInventoryRepository;

    @Autowired
    private ItemTemplateRepository itemTemplateRepository;

    @Autowired
    private ItemInstanceRepository itemInstanceRepository;

    @Autowired
    private ItemGrantRepository itemGrantRepository;

    private CharacterInventory character;

    @AfterAll
    static void closeProducer() {
        PRODUCER.destroy();
    }

    /** The service signs in as its own user, so a right that user lacks fails here. */
    @DynamicPropertySource
    static void signInAsTheService(DynamicPropertyRegistry registry) {
        RabbitTestBroker.signInAs(registry, RABBITMQ, RabbitTestBroker.INVENTORY);
    }

    @BeforeEach
    void aCharacterACatalogAndAQueueForTheItemGrants() {
        character = SystemActor.INVENTORY_PLAYER_EVENT_CONSUMER.run(() -> characterInventoryRepository.save(
                CharacterInventory.builder().playerId(player).coins(0L).build()));
        addItemTemplate(POTION);

        RabbitAdmin admin = new RabbitAdmin(PRODUCER);
        admin.declareQueue(itemGrants);
        admin.declareBinding(BindingBuilder.bind(itemGrants).to(itemEventsExchange).with("item.#"));
    }

    /** The portal writes templates as an admin, so the test does too. */
    private void addItemTemplate(String itemCode) {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(Jwt.withTokenValue("token")
                .header("alg", "none").claim(PublicIdClaim.CLAIM, ADMIN.toString()).build(), List.of()));
        itemTemplateRepository.save(ItemTemplates.aTemplate(itemCode).itemType(ItemType.HELMET).maxStackSize(POTION_STACK).build());
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void removeCommittedRows() {
        new RabbitAdmin(PRODUCER).deleteQueue(itemGrants.getName());
        itemInstanceRepository.deleteAllInBatch();
        itemGrantRepository.deleteAllInBatch();
        itemTemplateRepository.deleteAllInBatch();
        characterInventoryRepository.delete(character);
    }

    @Test
    void aPurchaseGetsItsItemGrantAsTheConsumer() {
        UUID purchase = UUID.randomUUID();

        serviceCommerce.send(RabbitMQConfig.PURCHASE_EVENTS_EXCHANGE, PurchaseCreatedPayload.EVENT_TYPE,
                purchaseCreated(purchase, QUANTITY, POTION));

        JsonNode sent = nextItemGrant();
        ItemGrant itemGrant = itemGrantRepository.findByPurchaseId(purchase).orElseThrow();
        assertThat(sent.get("eventType").asString()).isEqualTo("item.granted");
        assertThat(sent.get(EVENT_ID).asString()).isEqualTo(itemGrant.getPublicId().toString());
        assertThat(sent.get(DATA).get("purchasePublicId").asString()).isEqualTo(purchase.toString());
        assertThat(sent.get(DATA).has("reason")).as("a granted item grant has no reason").isFalse();
        assertThat(itemGrant.getCreatedBy()).isEqualTo(SystemActor.INVENTORY_PURCHASE_EVENT_CONSUMER.actorId());
        assertThat(stackSizes()).containsExactly(QUANTITY);
    }

    @Test
    void aRedeliveredPurchaseGetsTheSameItemGrantAgain() {
        UUID purchase = UUID.randomUUID();

        serviceCommerce.send(RabbitMQConfig.PURCHASE_EVENTS_EXCHANGE, PurchaseCreatedPayload.EVENT_TYPE,
                purchaseCreated(purchase, QUANTITY, POTION));
        serviceCommerce.send(RabbitMQConfig.PURCHASE_EVENTS_EXCHANGE, PurchaseCreatedPayload.EVENT_TYPE,
                purchaseCreated(purchase, QUANTITY, POTION));

        JsonNode first = nextItemGrant();
        JsonNode second = nextItemGrant();
        assertThat(second.get(EVENT_ID)).isEqualTo(first.get(EVENT_ID));
        assertThat(stackSizes()).containsExactly(QUANTITY);
    }

    @Test
    void aRedeliveredPurchaseStaysRejectedAfterItsCodeJoinsTheCatalog() {
        UUID purchase = UUID.randomUUID();

        serviceCommerce.send(RabbitMQConfig.PURCHASE_EVENTS_EXCHANGE, PurchaseCreatedPayload.EVENT_TYPE,
                purchaseCreated(purchase, QUANTITY, POISON));

        JsonNode sent = nextItemGrant();
        ItemGrant itemGrant = itemGrantRepository.findByPurchaseId(purchase).orElseThrow();
        assertThat(sent.get("eventType").asString()).isEqualTo("item.grant-rejected");
        assertThat(sent.get(EVENT_ID).asString()).isEqualTo(itemGrant.getPublicId().toString());
        assertThat(sent.get(DATA).get("purchasePublicId").asString()).isEqualTo(purchase.toString());
        assertThat(sent.get(DATA).get("reason").asString()).isEqualTo("UNKNOWN_ITEM_CODE");
        assertThat(itemGrant.getCreatedBy()).isEqualTo(SystemActor.INVENTORY_PURCHASE_EVENT_CONSUMER.actorId());
        assertThat(stackSizes()).isEmpty();

        addItemTemplate(POISON);

        serviceCommerce.send(RabbitMQConfig.PURCHASE_EVENTS_EXCHANGE, PurchaseCreatedPayload.EVENT_TYPE,
                purchaseCreated(purchase, QUANTITY, POISON));

        JsonNode sentAfterTemplateAddition = nextItemGrant();

        assertThat(sentAfterTemplateAddition.get("eventType").asString()).isEqualTo("item.grant-rejected");
        assertThat(sentAfterTemplateAddition.get(EVENT_ID).asString()).isEqualTo(itemGrant.getPublicId().toString());
        assertThat(stackSizes()).isEmpty();
    }

    private Message purchaseCreated(UUID purchase, int quantity, String itemCode) {
        String json = """
                {
                    "eventId": "%s",
                    "eventType": "purchase.created",
                    "eventVersion": 1,
                    "occurredAt": "2026-10-13T10:15:30Z",
                    "producer": "service-commerce",
                    "data": {
                        "purchasePublicId": "%s",
                        "playerPublicId": "%s",
                        "itemCode": "%s",
                        "quantity": %d
                    }
                }
                """.formatted(UUID.randomUUID(), purchase, player, itemCode, quantity);
        return MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .build();
    }

    private JsonNode nextItemGrant() {
        Message message = serviceCommerce.receive(itemGrants.getName(), RECEIVE_TIMEOUT_MILLIS);
        assertThat(message).as("inventory sent an item grant").isNotNull();
        return objectMapper.readTree(message.getBody());
    }

    private List<Integer> stackSizes() {
        return itemInstanceRepository.findAll().stream()
                .filter(stack -> character.getId().equals(stack.getCharacterInventory().getId()))
                .map(ItemInstance::getQuantity)
                .toList();
    }
}
