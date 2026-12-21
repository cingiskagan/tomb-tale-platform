package com.tombtale.serviceinventory.domain;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/**
 * Inventory's game numbers, bound from {@code game-rules.yml} (ADR 0041). A bad file stops the service at startup.
 *
 * @param startingCoins      the coins every new character starts with
 * @param startingOutfit     the codes of the templates every new character starts wearing
 * @param coinGifts          the codes a purchase pays coins for instead of items, each with the coins per copy
 * @param bagCells           how many cells a bag has
 * @param sellSharePercent   the share of an item's price a dealer pays for it
 * @param pools              the stats each pool rolls
 * @param ranges             what a line of each fixed stat is worth
 * @param scalingBandPercent what a line of each other stat is worth, in percent of the stat's reference
 * @param references         the reference of each stat that scales with the item level
 * @param drops              what the game server rolls when an enemy dies
 */
@SuppressWarnings("PMD.UseConcurrentHashMap") // the maps are filled once, then only read
@ConfigurationProperties("game-rules")
public record GameRules(
        Long startingCoins,
        List<String> startingOutfit,
        Map<String, Long> coinGifts,
        Integer bagCells,
        Integer sellSharePercent,
        Map<BonusPool, Set<Stat>> pools,
        Map<Stat, Range> ranges,
        Range scalingBandPercent,
        Map<Stat, Reference> references,
        DropRules drops
) {

    private static final int QUALITY_DECIMALS = 4;
    private static final int BEST_QUALITY = 10_000;

    /**
     * @throws IllegalArgumentException if a number is out of bounds, the outfit names a code twice, a gift is below
     *                                  1 coin, a pool is empty, or a stat has no range or reference
     */
    public GameRules {
        Objects.requireNonNull(startingCoins, "game-rules.starting-coins is missing");
        Objects.requireNonNull(startingOutfit, "game-rules.starting-outfit is missing");
        Objects.requireNonNull(coinGifts, "game-rules.coin-gifts is missing");
        Objects.requireNonNull(bagCells, "game-rules.bag-cells is missing");
        Objects.requireNonNull(sellSharePercent, "game-rules.sell-share-percent is missing");
        Objects.requireNonNull(scalingBandPercent, "game-rules.scaling-band-percent is missing");
        Objects.requireNonNull(drops, "game-rules.drops is missing");
        if (startingCoins < 0 || bagCells < 1) {
            throw new IllegalArgumentException("Starting coins are at least 0, and a bag has at least one cell");
        }
        if (Set.copyOf(startingOutfit).size() != startingOutfit.size()) {
            throw new IllegalArgumentException("The starting outfit names a code twice: " + startingOutfit);
        }
        startingOutfit = List.copyOf(startingOutfit);
        if (coinGifts.values().stream().anyMatch(coins -> coins < 1)) {
            throw new IllegalArgumentException("A coin gift is at least 1 coin: " + coinGifts);
        }
        coinGifts = Map.copyOf(coinGifts);
        new SellShare(sellSharePercent);
        // Enum collections, so a seeded roll picks the same stats on every run.
        Map<Stat, Range> knownRanges = new EnumMap<>(Stat.class);
        knownRanges.putAll(ranges);
        Map<Stat, Reference> knownReferences = new EnumMap<>(Stat.class);
        knownReferences.putAll(references);
        // Every stat, not only the pools', because a custom stand item's line may carry any.
        for (Stat stat : Stat.values()) {
            if (knownRanges.containsKey(stat) == knownReferences.containsKey(stat)) {
                throw new IllegalArgumentException(stat + " needs a range or a reference, and not both");
            }
        }
        Map<BonusPool, Set<Stat>> knownPools = new EnumMap<>(BonusPool.class);
        for (BonusPool pool : BonusPool.values()) {
            Set<Stat> stats = pools.getOrDefault(pool, Set.of());
            if (stats.isEmpty()) {
                throw new IllegalArgumentException("Pool " + pool + " has no stats");
            }
            knownPools.put(pool, Collections.unmodifiableSet(EnumSet.copyOf(stats)));
        }
        pools = Collections.unmodifiableMap(knownPools);
        ranges = Collections.unmodifiableMap(knownRanges);
        references = Collections.unmodifiableMap(knownReferences);
    }

    /**
     * @param pool   the pool an item's type rolls from
     * @param rarity the item's rarity, which says how many lines it rolls
     * @param random where the draws come from
     * @return one line per draw, any stat of the pool more than once, each with a quality from 0 to 1
     */
    public List<BonusLine> roll(BonusPool pool, Rarity rarity, RandomGenerator random) {
        List<Stat> stats = List.copyOf(pools.get(pool));
        return random.ints(rarity.bonusCount(), 0, stats.size())
                .mapToObj(stats::get)
                .sorted()
                .map(stat -> new BonusLine(stat, rollQuality(random)))
                .toList();
    }

    /**
     * @param bonus     an item's stored lines
     * @param itemLevel the item's level, which is its template's minimum level
     * @return the same lines, each with what it is worth under today's rules
     */
    public List<ValuedLine> valued(List<BonusLine> bonus, int itemLevel) {
        return bonus.stream()
                .map(line -> new ValuedLine(line.stat(), line.quality(),
                        rangeOf(line.stat(), itemLevel).valueAt(line.quality())))
                .toList();
    }

    /**
     * @param pool      a pool
     * @param itemLevel an item level, at least 1
     * @return each stat the pool rolls, with its range at the level
     */
    public Map<Stat, Range> rangesOf(BonusPool pool, int itemLevel) {
        return pools.get(pool).stream().collect(Collectors.toMap(
                stat -> stat, stat -> rangeOf(stat, itemLevel), (first, second) -> first, () -> new EnumMap<>(Stat.class)));
    }

    private Range rangeOf(Stat stat, int itemLevel) {
        Reference reference = references.get(stat);
        return reference == null ? ranges.get(stat) : scalingBandPercent.percentOf(reference.atLevel(itemLevel));
    }

    /** Four decimals, so a stored quality is exact and both 0 and 1 can come up. */
    private static BigDecimal rollQuality(RandomGenerator random) {
        return BigDecimal.valueOf(random.nextInt(BEST_QUALITY + 1), QUALITY_DECIMALS);
    }

    /**
     * What a line is worth at quality 0 and at quality 1, before it is rounded.
     *
     * @param min the lowest, above 0
     * @param max the highest
     */
    public record Range(BigDecimal min, BigDecimal max) {

        /** @throws IllegalArgumentException if the minimum is not above 0 or passes the maximum */
        public Range {
            if (min.signum() <= 0 || min.compareTo(max) > 0) {
                throw new IllegalArgumentException("A range runs from above 0 up to its max, not " + min + " to " + max);
            }
        }

        /**
         * @param quality a line's quality, which may pass 1
         * @return min + quality × (max − min), rounded with halves up, and at least 1
         */
        public int valueAt(BigDecimal quality) {
            return min.add(quality.multiply(max.subtract(min)))
                    .setScale(0, RoundingMode.HALF_UP)
                    .max(BigDecimal.ONE)
                    .intValueExact();
        }

        private Range percentOf(BigDecimal amount) {
            return new Range(amount.multiply(min).movePointLeft(2), amount.multiply(max).movePointLeft(2));
        }
    }

    /**
     * What a stat's lines are measured against: start + step × (level − 1).
     *
     * @param start the reference at item level 1, at least 1
     * @param step  what each level adds, at least 0
     */
    public record Reference(BigDecimal start, BigDecimal step) {

        /** @throws IllegalArgumentException if the start is below 1 or the step below 0 */
        public Reference {
            if (start.compareTo(BigDecimal.ONE) < 0 || step.signum() < 0) {
                throw new IllegalArgumentException(
                        "A reference starts at 1 or more and never falls, not " + start + " with step " + step);
            }
        }

        private BigDecimal atLevel(int itemLevel) {
            return start.add(step.multiply(BigDecimal.valueOf(itemLevel - 1L))).setScale(0, RoundingMode.HALF_UP);
        }
    }
}
