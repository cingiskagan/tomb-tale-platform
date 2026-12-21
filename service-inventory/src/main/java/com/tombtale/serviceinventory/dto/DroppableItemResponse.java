package com.tombtale.serviceinventory.dto;

import com.tombtale.serviceinventory.domain.ItemType;
import com.tombtale.serviceinventory.domain.Rarity;

/**
 * A template an enemy may drop.
 *
 * @param code         its code, which a grabbed drop names
 * @param name         the name shown on the ground
 * @param itemType     its type
 * @param minLevel     the level it takes to equip
 * @param lowestRarity the lowest rarity it comes in, which a lower roll becomes: green for jewelry, else gray
 */
public record DroppableItemResponse(String code, String name, ItemType itemType, int minLevel, Rarity lowestRarity) {
}
