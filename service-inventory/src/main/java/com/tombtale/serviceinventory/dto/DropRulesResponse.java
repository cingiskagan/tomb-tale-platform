package com.tombtale.serviceinventory.dto;

import com.tombtale.serviceinventory.domain.GameRules;
import com.tombtale.serviceinventory.domain.Rarity;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * What the game server needs to roll a drop and show it on the ground.
 *
 * @param coinsPerLevel     the coins of a kill for each level of the monster, drawn between the two ends
 * @param itemChancePercent how often a kill also drops an item
 * @param rarityPercent     how often a dropped item has each rarity, adding up to 100
 * @param maxCoins          the most coins inventory takes in one drop
 * @param items             every item that can drop, by code
 */
public record DropRulesResponse(
        GameRules.Range coinsPerLevel,
        BigDecimal itemChancePercent,
        Map<Rarity, BigDecimal> rarityPercent,
        long maxCoins,
        List<DroppableItemResponse> items
) {
}
