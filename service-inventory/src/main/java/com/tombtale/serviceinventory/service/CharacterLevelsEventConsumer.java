package com.tombtale.serviceinventory.service;

import com.tombtale.commons.audit.SystemActor;
import com.tombtale.commons.event.EventEnvelope;
import com.tombtale.serviceinventory.config.RabbitMQConfig;
import com.tombtale.serviceinventory.dto.event.CharacterLevelsChangedPayload;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Keeps the character's levels in every {@code character.levels-changed}, because inventory can't read
 * service-player's schema (ADR 0006).
 */
@Component
@RequiredArgsConstructor
public class CharacterLevelsEventConsumer {

    /** The listener's id, which a test uses to find its invocations. */
    public static final String LISTENER_ID = "inventory.character-levels-changed";

    private final CharacterInventoryService characterInventoryService;

    /**
     * Applies the levels as {@link SystemActor#INVENTORY_LEVELS_EVENT_CONSUMER}, because no person is behind it.
     *
     * @param event the delivered {@code character.levels-changed}
     */
    @RabbitListener(id = LISTENER_ID, queues = RabbitMQConfig.CHARACTER_LEVELS_QUEUE)
    public void onLevelsChanged(EventEnvelope<CharacterLevelsChangedPayload> event) {
        SystemActor.INVENTORY_LEVELS_EVENT_CONSUMER.run(() -> {
            characterInventoryService.applyLevels(event.data());
            return null;
        });
    }
}
