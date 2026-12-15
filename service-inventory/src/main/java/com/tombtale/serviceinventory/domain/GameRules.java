package com.tombtale.serviceinventory.domain;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * Inventory's game numbers, bound from {@code game-rules.yml} (ADR 0041). A bad file stops the service at startup.
 *
 * @param startingCoins    the coins every new character starts with
 * @param bagCells         how many cells a bag has
 * @param sellSharePercent the share of an item's price a dealer pays for it
 * @param pools            the stats each pool rolls
 * @param ranges           what a roll of each stat gives
 */
@SuppressWarnings("PMD.UseConcurrentHashMap") // the maps are filled once, then only read
@ConfigurationProperties("game-rules")
public record GameRules(
        Long startingCoins,
        Integer bagCells,
        Integer sellSharePercent,
        Map<BonusPool, Set<Stat>> pools,
        Map<Stat, Range> ranges
) {

    /** @throws IllegalArgumentException if a number is out of bounds, a pool is empty or a pool stat has no range */
    public GameRules {
        Objects.requireNonNull(startingCoins, "game-rules.starting-coins is missing");
        Objects.requireNonNull(bagCells, "game-rules.bag-cells is missing");
        Objects.requireNonNull(sellSharePercent, "game-rules.sell-share-percent is missing");
        if (startingCoins < 0 || bagCells < 1) {
            throw new IllegalArgumentException("Starting coins are at least 0, and a bag has at least one cell");
        }
        new SellShare(sellSharePercent);
        // Enum collections, so a seeded roll picks the same stats on every run.
        Map<Stat, Range> knownRanges = new EnumMap<>(Stat.class);
        knownRanges.putAll(ranges);
        Map<BonusPool, Set<Stat>> knownPools = new EnumMap<>(BonusPool.class);
        for (BonusPool pool : BonusPool.values()) {
            Set<Stat> stats = pools.getOrDefault(pool, Set.of());
            if (stats.isEmpty()) {
                throw new IllegalArgumentException("Pool " + pool + " has no stats");
            }
            if (!knownRanges.keySet().containsAll(stats)) {
                throw new IllegalArgumentException("Pool " + pool + " has a stat with no range: " + stats);
            }
            knownPools.put(pool, Collections.unmodifiableSet(EnumSet.copyOf(stats)));
        }
        pools = Collections.unmodifiableMap(knownPools);
        ranges = Collections.unmodifiableMap(knownRanges);
    }

    /**
     * @param pool   the pool an item's type rolls from
     * @param rarity the item's rarity, which says how many lines it rolls
     * @param random where the draws come from
     * @return one line per draw, any stat of the pool more than once, each value within its stat's range
     */
    public List<BonusLine> roll(BonusPool pool, Rarity rarity, RandomGenerator random) {
        List<Stat> stats = List.copyOf(pools.get(pool));
        return random.ints(rarity.bonusCount(), 0, stats.size())
                .mapToObj(stats::get)
                .sorted()
                .map(stat -> new BonusLine(stat, ranges.get(stat).roll(random)))
                .toList();
    }

    /**
     * @param pool a pool
     * @return each stat the pool rolls, with its range
     */
    public Map<Stat, Range> rangesOf(BonusPool pool) {
        Map<Stat, Range> rangesOfPool = new EnumMap<>(ranges);
        rangesOfPool.keySet().retainAll(pools.get(pool));
        return Collections.unmodifiableMap(rangesOfPool);
    }

    /**
     * The values one stat rolls, both ends included.
     *
     * @param min the lowest, at least 1
     * @param max the highest
     */
    public record Range(int min, int max) {

        /** @throws IllegalArgumentException if the minimum is below 1 or passes the maximum */
        public Range {
            if (min < 1 || min > max) {
                throw new IllegalArgumentException("A range runs from at least 1 up to its max, not " + min + " to " + max);
            }
        }

        int roll(RandomGenerator random) {
            // A long bound, so a max of Integer.MAX_VALUE doesn't wrap below the min.
            return (int) random.nextLong(min, max + 1L);
        }
    }
}
