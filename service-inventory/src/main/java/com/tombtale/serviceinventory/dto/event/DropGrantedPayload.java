package com.tombtale.serviceinventory.dto.event;

import com.tombtale.serviceinventory.domain.Rarity;

import java.util.UUID;

/**
 * The data of {@code drop.granted}, which tells the game server a grabbed item is in the bag. The inventory read
 * shows the item's stats.
 *
 * @param dropId            the drop the game server named
 * @param characterPublicId the character that got the item
 * @param itemPublicId      the new item
 * @param itemCode          its template's code
 * @param rarity            its rarity
 */
public record DropGrantedPayload(
        UUID dropId, UUID characterPublicId, UUID itemPublicId, String itemCode, Rarity rarity) {

    /** The event type, which is also the routing key. */
    public static final String EVENT_TYPE = "drop.granted";
}
