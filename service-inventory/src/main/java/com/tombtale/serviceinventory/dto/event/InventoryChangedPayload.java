package com.tombtale.serviceinventory.dto.event;

import com.tombtale.serviceinventory.domain.Stat;

import java.util.Map;
import java.util.UUID;

/**
 * The data of {@code inventory.changed}, which tells the game server a character's equipment changed (ADR 0039).
 *
 * @param characterPublicId the character
 * @param playerPublicId    the player who owns it
 * @param equipmentStats    what its equipment adds up to now, as the read's {@code equipmentStats}
 */
public record InventoryChangedPayload(UUID characterPublicId, UUID playerPublicId, Map<Stat, Integer> equipmentStats) {

    /** The event type, which is also the routing key. */
    public static final String EVENT_TYPE = "inventory.changed";

    public static final int EVENT_VERSION = 1;
}
