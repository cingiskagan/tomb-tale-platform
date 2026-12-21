package com.tombtale.serviceinventory.service;

import com.tombtale.commons.event.EventEnvelope;
import com.tombtale.serviceinventory.config.RabbitMQConfig;
import com.tombtale.serviceinventory.dto.event.DropGrantedPayload;
import com.tombtale.serviceinventory.dto.event.ItemGrantPayload;
import com.tombtale.serviceinventory.entity.ItemDrop;
import com.tombtale.serviceinventory.entity.ItemGrant;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Sends an item grant or a grabbed item to {@code item.events} and waits until the broker confirms it.
 */
@Component
public class ItemGrantPublisher {

    private static final String PRODUCER = "service-inventory";
    private static final int EVENT_VERSION = 1;

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;
    private final Duration confirmTimeout;

    /** The confirm timeout comes from {@code app.publish} in application.yml. */
    public ItemGrantPublisher(
            RabbitTemplate rabbitTemplate,
            ObjectMapper objectMapper,
            @Value("${app.publish.confirm-timeout}") Duration confirmTimeout) {
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
        this.confirmTimeout = confirmTimeout;
    }

    /**
     * Sends the item grant as its outcome's event type. Its {@code eventId} is the item grant's {@code publicId},
     * so an item grant sent twice carries the same id.
     *
     * @param itemGrant the saved item grant
     * @throws org.springframework.amqp.AmqpException if the broker does not confirm the message
     */
    public void publish(ItemGrant itemGrant) {
        send(itemGrant.getPublicId(), itemGrant.getOutcome().eventType(), itemGrant.getCreatedAt(),
                new ItemGrantPayload(itemGrant.getPurchaseId(), itemGrant.getReason()));
    }

    /**
     * Sends {@code drop.granted} for a grabbed item, with the drop's {@code publicId} as its {@code eventId}.
     *
     * @param drop the saved drop
     * @throws org.springframework.amqp.AmqpException if the broker does not confirm the message
     */
    public void publish(ItemDrop drop) {
        send(drop.getPublicId(), DropGrantedPayload.EVENT_TYPE, drop.getCreatedAt(), new DropGrantedPayload(
                drop.getDropId(), drop.getCharacterId(), drop.getItemId(), drop.getItemCode(), drop.getRarity()));
    }

    private void send(UUID eventId, String eventType, Instant occurredAt, Object data) {
        EventEnvelope<Object> envelope =
                new EventEnvelope<>(eventId, eventType, EVENT_VERSION, occurredAt, PRODUCER, data);
        Message message = MessageBuilder.withBody(objectMapper.writeValueAsBytes(envelope))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setMessageId(eventId.toString())
                .build();

        rabbitTemplate.invoke(operations -> {
            operations.send(RabbitMQConfig.ITEM_EVENTS_EXCHANGE, eventType, message);
            operations.waitForConfirmsOrDie(confirmTimeout.toMillis());
            return null;
        });
    }
}
