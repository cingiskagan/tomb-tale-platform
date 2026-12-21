package com.tombtale.serviceinventory.dto.event;

import com.tombtale.serviceinventory.domain.Rarity;

import java.util.UUID;

/**
 * The data of {@code drop.collected}, which the game server sends on {@code game.events} (ADR 0047). It carries
 * either the coins of a kill or the item a player grabbed, never both.
 *
 * @param dropId            the id the server made for this drop, the same in every repeat
 * @param characterPublicId the character that gets it
 * @param coins             the coins, or null for an item
 * @param itemCode          the item's template, or null for coins
 * @param rarity            the rarity the item showed on the ground, or null for coins
 */
public record DropCollectedPayload(UUID dropId, UUID characterPublicId, Long coins, String itemCode, Rarity rarity) {

    /** The event type, which is also the routing key. */
    public static final String EVENT_TYPE = "drop.collected";

    /** @return whether the ids are there, with either coins or a whole item */
    public boolean isComplete() {
        boolean item = itemCode != null && rarity != null;
        boolean noItem = itemCode == null && rarity == null;
        return dropId != null && characterPublicId != null && (coins == null ? item : noItem);
    }
}
