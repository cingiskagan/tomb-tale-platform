package com.tombtale.servicecommerce.service;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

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
import com.tombtale.commons.entity.OutboxEvent;
import com.tombtale.commons.outbox.OutboxEventRepository;
import com.tombtale.servicecommerce.domain.PurchaseStatus;
import com.tombtale.commons.support.RabbitTestBroker;
import com.tombtale.servicecommerce.config.RabbitMQConfig;
import com.tombtale.servicecommerce.entity.Purchase;
import com.tombtale.servicecommerce.repository.PurchaseRepository;
import com.tombtale.servicecommerce.support.PostgresTestBase;

@SuppressWarnings({ "PMD.TooManyStaticImports"})
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.auto-startup=true")
@ActiveProfiles("test")
class PlayerEventConsumerTest extends PostgresTestBase {

    private static final long DELIVERY_TIMEOUT_MILLIS = 10_000L;

    private static final String PLAYER_ID = "3c9a6f10-0b44-4c8e-8f37-1d2a9c7b5e60";
    private static final String ROUTING_KEY = "player.created";

    String messageJsonValid = """
            {
                "eventId": "8b1f0c4e-2a77-4f2e-9a2c-6d0f1b3c5e21",
                "eventType": "player.created",
                "eventVersion": 1,
                "occurredAt": "2026-09-23T10:15:30Z",
                "producer": "service-player",
                "data": {
                    "playerPublicId": "%s",
                    "characterPublicId": "77d2b381-5e19-4a6d-9c03-2f8ab41d7e55"
                }
            }
            """.formatted(PLAYER_ID);

    String messageJsonInvalid = """
            {
                "eventId": "8b1f0c4e-2a77-4f2e-9a2c-6d0f1b3c5e21",
                "eventType": "player.created",
                "eventVersion": 1,
                "occurredAt": "2026-09-23T10:15:30Z",
                "producer": "service-player",
                "data": {
                    "playerPublicId": null,
                    "characterPublicId": "77d2b381-5e19-4a6d-9c03-2f8ab41d7e55"
                }
            }
            """;

    Message messageValid = MessageBuilder.withBody(messageJsonValid.getBytes(StandardCharsets.UTF_8))
            .setContentType(MessageProperties.CONTENT_TYPE_JSON).build();

    Message messageInvalid = MessageBuilder.withBody(messageJsonInvalid.getBytes(StandardCharsets.UTF_8))
            .setContentType(MessageProperties.CONTENT_TYPE_JSON).build();

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private PurchaseRepository purchaseRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private RabbitListenerTestHarness harness;

    @Autowired
    private AmqpAdmin amqpAdmin;

    static final RabbitMQContainer RABBITMQ = RabbitTestBroker.start();

    /** Events come from service-player's user, as in production. */
    private static final CachingConnectionFactory PRODUCER = RabbitTestBroker.connect(RABBITMQ, RabbitTestBroker.PLAYER);

    private final RabbitTemplate servicePlayer = new RabbitTemplate(PRODUCER);

    @AfterAll
    static void closeProducer() {
        PRODUCER.destroy();
    }

    /** The service signs in as its own user, so a right that user lacks fails here. */
    @DynamicPropertySource
    static void signInAsTheService(DynamicPropertyRegistry registry) {
        RabbitTestBroker.signInAs(registry, RABBITMQ, RabbitTestBroker.COMMERCE);
    }

    @TestConfiguration
    @RabbitListenerTest(spy = true, capture = true)
    static class ListenerHarness {
    }

    @AfterEach
    void removePurchases() {
        PlayerEventConsumer consumerSpy = harness.getSpy(PlayerEventConsumer.LISTENER_ID);
        Mockito.reset(consumerSpy);
        amqpAdmin.purgeQueue(RabbitMQConfig.PLAYER_CREATED_DLQ, false);
        purchaseRepository.deleteAllInBatch();
        outboxEventRepository.deleteAllInBatch();
    }

    @Test
    void sameEventTwiceGivesOnePurchase() throws InterruptedException {

        servicePlayer.send(RabbitMQConfig.PLAYER_EVENTS_EXCHANGE, ROUTING_KEY, messageValid);
        servicePlayer.send(RabbitMQConfig.PLAYER_EVENTS_EXCHANGE, ROUTING_KEY, messageValid);

        InvocationData data1 = harness
                .getNextInvocationDataFor(PlayerEventConsumer.LISTENER_ID, DELIVERY_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        InvocationData data2 = harness
                .getNextInvocationDataFor(PlayerEventConsumer.LISTENER_ID, DELIVERY_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);

        assertThat(data1).isNotNull();
        assertThat(data2).isNotNull();
        assertThat(data1.getThrowable()).isNull();
        assertThat(data2.getThrowable()).isNull();

        List<Purchase> receivedPurchases = purchaseRepository.findAll().stream()
                .filter(purchase -> PLAYER_ID.equals(purchase.getPlayerId().toString())).toList();

        assertThat(receivedPurchases).hasSize(1);
        assertThat(announcements(receivedPurchases.getFirst())).hasSize(1);
    }

    /** The beginner set waits in PENDING, with its purchase.created in the outbox, until inventory grants it. */
    @Test
    void theBeginnerSetIsAPendingPurchaseForInventory() throws InterruptedException {
        servicePlayer.send(RabbitMQConfig.PLAYER_EVENTS_EXCHANGE, ROUTING_KEY, messageValid);

        InvocationData data = harness
                .getNextInvocationDataFor(PlayerEventConsumer.LISTENER_ID, DELIVERY_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);

        assertThat(data).isNotNull();
        assertThat(data.getThrowable()).isNull();
        Purchase purchase = purchaseRepository.findAll().stream()
                .filter(candidate -> PLAYER_ID.equals(candidate.getPlayerId().toString()))
                .findFirst().orElseThrow();
        assertThat(purchase.getItemCode()).isEqualTo("BEGINNER_SET");
        assertThat(purchase.getStatus()).isEqualTo(PurchaseStatus.PENDING);
        assertThat(purchase.getTotalPrice()).isZero();
        assertThat(announcements(purchase)).singleElement().satisfies(event -> {
            assertThat(event.getEventType()).isEqualTo("purchase.created");
            assertThat(event.getPayload()).contains("\"BEGINNER_SET\"");
        });
    }

    private List<OutboxEvent> announcements(Purchase purchase) {
        return outboxEventRepository.findAll().stream()
                .filter(event -> purchase.getPublicId().equals(event.getAggregateId()))
                .toList();
    }

    @Test
    void consumedEventIsWrittenByTheConsumer() throws InterruptedException {
        servicePlayer.send(RabbitMQConfig.PLAYER_EVENTS_EXCHANGE, ROUTING_KEY, messageValid);

        InvocationData data = harness
                .getNextInvocationDataFor(PlayerEventConsumer.LISTENER_ID, DELIVERY_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);

        assertThat(data).isNotNull();
        assertThat(data.getThrowable()).isNull();

        Purchase purchase = purchaseRepository.findAll().stream()
                .filter(candidate -> PLAYER_ID.equals(candidate.getPlayerId().toString()))
                .findFirst().orElseThrow();
        UUID consumer = SystemActor.COMMERCE_PLAYER_EVENT_CONSUMER.actorId();

        assertThat(purchase.getCreatedBy()).isEqualTo(consumer);
        assertThat(purchase.getUpdatedBy()).isEqualTo(consumer);
    }

    @Test
    void failedEventsGoToDlqAfterThreeTries() throws InterruptedException {
        PlayerEventConsumer consumerSpy = harness.getSpy(PlayerEventConsumer.LISTENER_ID);
        doThrow(new IllegalStateException("test")).when(consumerSpy).onPlayerCreated(any());

        servicePlayer.send(RabbitMQConfig.PLAYER_EVENTS_EXCHANGE, ROUTING_KEY, messageValid);

        Message message = rabbitTemplate.receive(RabbitMQConfig.PLAYER_CREATED_DLQ, DELIVERY_TIMEOUT_MILLIS);
        assertThat(message).isNotNull();

        InvocationData data1 = harness
                .getNextInvocationDataFor(PlayerEventConsumer.LISTENER_ID, DELIVERY_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        InvocationData data2 = harness
                .getNextInvocationDataFor(PlayerEventConsumer.LISTENER_ID, DELIVERY_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        InvocationData data3 = harness
                .getNextInvocationDataFor(PlayerEventConsumer.LISTENER_ID, DELIVERY_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        InvocationData data4 = harness
                .getNextInvocationDataFor(PlayerEventConsumer.LISTENER_ID, DELIVERY_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);

        assertThat(data1).isNotNull();
        assertThat(data2).isNotNull();
        assertThat(data3).isNotNull();
        assertThat(data4).isNotNull();
        assertThat(data1.getThrowable()).isNotNull();
        assertThat(data2.getThrowable()).isNotNull();
        assertThat(data3.getThrowable()).isNotNull();
        assertThat(data4.getThrowable()).isNotNull();

        InvocationData data5 = harness
                .getNextInvocationDataFor(PlayerEventConsumer.LISTENER_ID, 1L, TimeUnit.SECONDS);

        assertThat(data5).isNull();
    }

    @Test
    void invalidMessageGoesToDlqImmediately() {

        PlayerEventConsumer consumerSpy = harness.getSpy(PlayerEventConsumer.LISTENER_ID);

        servicePlayer.send(RabbitMQConfig.PLAYER_EVENTS_EXCHANGE, ROUTING_KEY, messageInvalid);

        Message message = rabbitTemplate.receive(RabbitMQConfig.PLAYER_CREATED_DLQ, DELIVERY_TIMEOUT_MILLIS);
        assertThat(message).isNotNull();

        verify(consumerSpy, never()).onPlayerCreated(any());
    }
}
