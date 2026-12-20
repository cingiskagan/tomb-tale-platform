package com.tombtale.servicecommerce.service;

import com.tombtale.commons.audit.SystemActor;
import com.tombtale.commons.event.EventEnvelope;
import com.tombtale.servicecommerce.config.RabbitMQConfig;
import com.tombtale.servicecommerce.dto.event.PlayerCreatedPayload;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Gives every new player the beginner set, as a free purchase that inventory grants like any other (ADR 0046).
 */
@Component
@RequiredArgsConstructor
public class PlayerEventConsumer {

    /** The listener's id, which a test uses to find its invocations. */
    public static final String LISTENER_ID = "commerce.player-created";

    private final PurchaseService purchaseService;

    /**
     * Saves the beginner set as {@link SystemActor#COMMERCE_PLAYER_EVENT_CONSUMER}, because no person is behind it.
     *
     * @param event the delivered {@code player.created}
     */
    @RabbitListener(id = LISTENER_ID, queues = RabbitMQConfig.PLAYER_CREATED_QUEUE)
    public void onPlayerCreated(EventEnvelope<PlayerCreatedPayload> event) {
        SystemActor.COMMERCE_PLAYER_EVENT_CONSUMER.run(() -> {
            purchaseService.giveBeginnerSet(event.data().playerPublicId());
            return null;
        });
    }
}
