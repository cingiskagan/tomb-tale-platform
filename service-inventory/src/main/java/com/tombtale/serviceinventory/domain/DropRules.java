package com.tombtale.serviceinventory.domain;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * What the game server rolls when an enemy dies, from {@code game-rules.drops} (ADR 0047).
 *
 * @param coinsPerLevel     the coins of a kill for each level of the monster, drawn between the two ends
 * @param itemChancePercent how often a kill also drops an item
 * @param rarityPercent     how often a dropped item has each rarity, adding up to 100
 * @param maxCoins          the most coins one drop may pay, so a broken game server can't flood the economy
 */
@SuppressWarnings("PMD.UseConcurrentHashMap") // the map is filled once, then only read
public record DropRules(
        GameRules.Range coinsPerLevel,
        BigDecimal itemChancePercent,
        Map<Rarity, BigDecimal> rarityPercent,
        Long maxCoins
) {

    private static final BigDecimal ALL = BigDecimal.valueOf(100);

    /** @throws IllegalArgumentException if a percent is out of bounds, or the rarities don't add up to 100 */
    public DropRules {
        Objects.requireNonNull(coinsPerLevel, "game-rules.drops.coins-per-level is missing");
        Objects.requireNonNull(itemChancePercent, "game-rules.drops.item-chance-percent is missing");
        Objects.requireNonNull(rarityPercent, "game-rules.drops.rarity-percent is missing");
        Objects.requireNonNull(maxCoins, "game-rules.drops.max-coins is missing");
        if (itemChancePercent.signum() < 0 || itemChancePercent.compareTo(ALL) > 0) {
            throw new IllegalArgumentException("The item chance is 0 to 100 percent, not " + itemChancePercent);
        }
        if (maxCoins <= 0) {
            throw new IllegalArgumentException("A drop may pay at least 1 coin, not " + maxCoins);
        }
        Map<Rarity, BigDecimal> known = new EnumMap<>(Rarity.class);
        known.putAll(rarityPercent);
        if (known.size() != Rarity.values().length) {
            throw new IllegalArgumentException("Every rarity needs a percent: " + Arrays.toString(Rarity.values()));
        }
        if (known.values().stream().anyMatch(percent -> percent.signum() < 0)
                || known.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add).compareTo(ALL) != 0) {
            throw new IllegalArgumentException("The rarities add up to 100 percent, none below 0: " + known);
        }
        rarityPercent = Collections.unmodifiableMap(known);
    }
}
