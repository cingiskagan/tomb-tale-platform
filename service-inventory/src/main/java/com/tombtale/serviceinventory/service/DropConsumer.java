package com.tombtale.serviceinventory.service;

import com.tombtale.commons.audit.SystemActor;
import com.tombtale.commons.event.EventEnvelope;
import com.tombtale.serviceinventory.config.RabbitMQConfig;
import com.tombtale.serviceinventory.dto.event.DropCollectedPayload;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Applies the game server's {@code drop.collected}. A grabbed item is acknowledged only after the broker confirms
 * the answer, so a crash between the two redelivers the drop, and the same answer goes out again.
 */
@Component
@RequiredArgsConstructor
public class DropConsumer {

    /** The listener's id. */
    public static final String LISTENER_ID = "inventory.drop-collected";

    private final DropService dropService;
    private final ItemGrantPublisher itemGrantPublisher;

    /**
     * Commits the drop as {@link SystemActor#INVENTORY_DROP_CONSUMER}, then answers a grabbed item. Coins get no
     * answer, because the game server rolled them itself.
     *
     * @param event the delivered {@code drop.collected}
     */
    @RabbitListener(id = LISTENER_ID, queues = RabbitMQConfig.DROP_COLLECTED_QUEUE)
    public void onDropCollected(EventEnvelope<DropCollectedPayload> event) {
        SystemActor.INVENTORY_DROP_CONSUMER.run(() -> dropService.grant(event.data()))
                .ifPresent(itemGrantPublisher::publish);
    }
}
