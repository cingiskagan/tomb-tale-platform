package com.tombtale.serviceinventory.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.boot.context.properties.bind.BindException;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.DoubleSummaryStatistics;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

/**
 * The committed game-rules.yml, bound as the service binds it.
 */
// One class binds the one file, whose every rule needs a test.
@SuppressWarnings({"PMD.TooManyMethods", "PMD.UseConcurrentHashMap"})
class GameRulesTest {

    private static final int ROLLS = 2000;
    private static final double NEAR_AN_END = 0.01;
    /** The Curved Bronze Knife's. */
    private static final int KNIFE_LEVEL = 6;
    private static final int HIGHEST_LEVEL = 100;
    private static final int HIGHEST_STAT = 10_000;
    private static final int SET_BONUSES = 3;
    private static final long SEED = 20_261_112L;
    private static final long BEGINNER_SET_COINS = 1000L;

    private final RandomGenerator random = new SplittableRandom(SEED);
    private final GameRules rules = bind(Map.of());

    @Test
    void itemTypesShareAPoolAsTheDesignGroupsThem() {
        assertThat(Arrays.stream(ItemType.values()).collect(Collectors.groupingBy(ItemType::bonusPool)))
                .containsOnly(
                        entry(BonusPool.WEAPON, List.of(ItemType.ONE_HANDED_WEAPON, ItemType.TWO_HANDED_WEAPON)),
                        entry(BonusPool.ARMOR_PIECE, List.of(
                                ItemType.SHIELD, ItemType.HELMET, ItemType.ARMOR, ItemType.GLOVES, ItemType.BOOTS)),
                        entry(BonusPool.JEWELRY, List.of(ItemType.AMULET, ItemType.RING)));
    }

    /** The committed file gives weapons the offense stats, armor pieces the rest and jewelry all of them. */
    @Test
    void weaponsRollOffenseArmorPiecesTheRestAndJewelryAnyStat() {
        Set<Stat> offense = EnumSet.range(Stat.DAMAGE, Stat.CRIT_DAMAGE);

        assertThat(rules.pools().get(BonusPool.WEAPON)).isEqualTo(offense);
        assertThat(rules.pools().get(BonusPool.ARMOR_PIECE))
                .isEqualTo(EnumSet.complementOf(EnumSet.copyOf(offense)));
        assertThat(rules.pools().get(BonusPool.JEWELRY)).isEqualTo(EnumSet.allOf(Stat.class));
    }

    @ParameterizedTest
    @EnumSource(Rarity.class)
    void anItemRollsALineForEachBonusItsRarityAddsWithAStatsLinesTogether(Rarity rarity) {
        for (BonusPool pool : BonusPool.values()) {
            for (int roll = 0; roll < ROLLS; roll++) {
                List<Stat> stats = rules.roll(pool, rarity, random).stream().map(BonusLine::stat).toList();
                assertThat(stats).as(pool.name()).hasSize(rarity.bonusCount()).isSorted();
                assertThat(rules.pools().get(pool)).containsAll(stats);
            }
        }
    }

    /** A lucky red weapon draws the same stat five times, and the lowest draw is quality 0. */
    @Test
    void aStatCanRollMoreThanOnce() {
        RandomGenerator alwaysTheLowest = () -> 0L;

        assertThat(rules.roll(BonusPool.WEAPON, Rarity.RED, alwaysTheLowest))
                .hasSize(Rarity.RED.bonusCount())
                .allSatisfy(line -> assertThat(line.stat()).isEqualTo(Stat.DAMAGE))
                .allSatisfy(line -> assertThat(line.quality()).isZero());
    }

    /** Rolled qualities never leave 0 to 1, and come close to both ends. */
    @Test
    void aRollDrawsItsQualityFromZeroToOne() {
        DoubleSummaryStatistics qualities = Stream.generate(() -> rules.roll(BonusPool.JEWELRY, Rarity.RED, random))
                .limit(ROLLS)
                .flatMap(List::stream)
                .mapToDouble(line -> line.quality().doubleValue())
                .summaryStatistics();

        assertThat(qualities.getMin()).isBetween(0.0, NEAR_AN_END);
        assertThat(qualities.getMax()).isBetween(1 - NEAR_AN_END, 1.0);
    }

    /** The task list's table: what the three scaling stats' lines are worth at quality 0 and 1, per item level. */
    @ParameterizedTest
    @CsvSource({
            "1, 1, 2, 1, 2, 3, 9",
            "2, 1, 3, 1, 3, 4, 11",
            "3, 1, 4, 1, 4, 4, 13",
            "4, 2, 5, 2, 5, 5, 14",
            "5, 2, 5, 2, 5, 5, 16",
            "6, 2, 6, 2, 6, 6, 18",
            "7, 2, 7, 2, 7, 7, 20",
            "8, 3, 8, 3, 8, 7, 22",
            "9, 3, 9, 3, 8, 8, 23",
            "10, 3, 9, 3, 9, 8, 25"
    })
    void threeStatsScaleWithTheItemLevel(
            int level, int minDamage, int maxDamage, int minArmor, int maxArmor, int minHp, int maxHp) {
        assertThat(valuesAt(level, "0")).containsAllEntriesOf(
                Map.of(Stat.DAMAGE, minDamage, Stat.ARMOR, minArmor, Stat.MAX_HP, minHp));
        assertThat(valuesAt(level, "1")).containsAllEntriesOf(
                Map.of(Stat.DAMAGE, maxDamage, Stat.ARMOR, maxArmor, Stat.MAX_HP, maxHp));
    }

    /** The line example in docs/design/items.md: the knife's damage line gives +2, +4 and +6. Past quality 1, more. */
    @ParameterizedTest
    @CsvSource({"0, 2", "0.5, 4", "1, 6", "2, 11"})
    void theKnifesDamageLineFollowsItsQuality(String quality, int value) {
        assertThat(valuesAt(KNIFE_LEVEL, quality)).containsEntry(Stat.DAMAGE, value);
    }

    /** The other four stats give the same at any level, and a half rounds up: 5 + 0.1 x 15 is 6.5, so 7. */
    @ParameterizedTest
    @CsvSource({"0, 1, 5, 5, 1", "0.1, 1, 7, 7, 1", "0.25, 2, 9, 9, 2", "1, 3, 20, 20, 3"})
    void fixedStatsIgnoreTheItemLevel(String quality, int critChance, int critDamage, int stamina, int regeneration) {
        Map<Stat, Integer> expected = Map.of(Stat.CRIT_CHANCE, critChance, Stat.CRIT_DAMAGE, critDamage,
                Stat.MAX_STAMINA, stamina, Stat.STAMINA_REGENERATION, regeneration);

        assertThat(valuesAt(1, quality)).containsAllEntriesOf(expected);
        assertThat(valuesAt(KNIFE_LEVEL, quality)).containsAllEntriesOf(expected);
    }

    /** With everything at the API's limits, nine slots of red items, each a base stat and a set's three, fit an int. */
    @Test
    void theLargestEquipmentAddsUpWithinAnInt() {
        long slots = EquipmentSlot.values().length;
        long baseAndSets = slots * (1 + SET_BONUSES) * HIGHEST_STAT;

        assertThat(valuesAt(HIGHEST_LEVEL, "9999.9999").values())
                .allSatisfy(value -> assertThat(slots * Rarity.RED.bonusCount() * value + baseAndSets)
                        .isLessThan(Integer.MAX_VALUE));
    }

    /** Startup stops on a bad range, band or reference, an unknown stat, or a number out of bounds. */
    @ParameterizedTest
    @CsvSource({
            "game-rules.ranges.CRIT_CHANCE.min, 4",
            "game-rules.ranges.CRIT_CHANCE.min, 0",
            "game-rules.ranges.GOLD_FIND.min, 1",
            "game-rules.scaling-band-percent.min, 31",
            "game-rules.references.DAMAGE.start, 0",
            "game-rules.references.DAMAGE.step, -1",
            "game-rules.pools.WEAPON[0], GOLD_FIND",
            "game-rules.starting-coins, -1",
            "game-rules.coin-gifts.BEGINNER_SET, 0",
            "game-rules.bag-cells, 0",
            "game-rules.sell-share-percent, 101",
            "game-rules.drops.item-chance-percent, 101",
            "game-rules.drops.item-chance-percent, -1",
            "game-rules.drops.rarity-percent.RED, 5",
            "game-rules.drops.coins-per-level.min, 0",
            "game-rules.drops.max-coins, 0"
    })
    void aBadValueIsRefused(String key, String value) {
        assertThatThrownBy(() -> bind(Map.of(key, value))).isInstanceOf(BindException.class);
    }

    /** A new character wears the club and the smock, a code named twice stops startup, and the gift's code keeps its case. */
    @Test
    void theStartingOutfitNamesEachCodeOnce() {
        assertThat(rules.startingOutfit()).containsExactly("CLUB_WOOD", "SMOCK_HEMP");
        assertThat(rules.coinGifts()).containsExactly(entry("BEGINNER_SET", BEGINNER_SET_COINS));
        assertThatThrownBy(() -> bind(Map.of(
                "game-rules.starting-outfit[0]", "CLUB_WOOD", "game-rules.starting-outfit[1]", "CLUB_WOOD")))
                .rootCause().hasMessageContaining("names a code twice");
    }

    /** A stat with neither a range nor a reference has no value, and one with both has two, so startup stops. */
    @Test
    void aStatNeedsARangeOrAReferenceAndNotBoth() {
        GameRules.Range range = rules.ranges().get(Stat.CRIT_CHANCE);

        assertThatThrownBy(() -> new GameRules(
                0L, List.of(), Map.of(), 1, 0, rules.pools(), rules.ranges(), rules.scalingBandPercent(), Map.of(),
                rules.drops()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("DAMAGE needs");
        assertThatThrownBy(() -> bind(Map.of(
                "game-rules.ranges.DAMAGE.min", range.min(), "game-rules.ranges.DAMAGE.max", range.max())))
                .rootCause().hasMessageContaining("DAMAGE needs");
    }

    /** A rarity left out, or one below 0 in a sum that is still 100, stops startup. */
    @Test
    void everyRarityHasAPercentOfAtLeastZero() {
        DropRules drops = rules.drops();
        Map<Rarity, BigDecimal> negative = new EnumMap<>(drops.rarityPercent());
        negative.merge(Rarity.GRAY, BigDecimal.ONE, BigDecimal::add);
        negative.merge(Rarity.RED, BigDecimal.ONE.negate(), BigDecimal::add);

        assertThatThrownBy(() -> new DropRules(drops.coinsPerLevel(), drops.itemChancePercent(),
                Map.of(Rarity.GRAY, new BigDecimal("100")), drops.maxCoins()))
                .hasMessageContaining("Every rarity needs a percent");
        assertThatThrownBy(() -> new DropRules(
                drops.coinsPerLevel(), drops.itemChancePercent(), negative, drops.maxCoins()))
                .hasMessageContaining("none below 0");
    }

    /** What one line of each stat is worth. */
    private Map<Stat, Integer> valuesAt(int itemLevel, String quality) {
        List<BonusLine> oneOfEach = Arrays.stream(Stat.values())
                .map(stat -> new BonusLine(stat, new BigDecimal(quality)))
                .toList();
        return ValuedLine.totals(rules.valued(oneOfEach, itemLevel));
    }

    private static GameRules bind(Map<String, Object> overrides) {
        MutablePropertySources sources = new MutablePropertySources();
        sources.addLast(new MapPropertySource("overrides", overrides));
        try {
            new YamlPropertySourceLoader()
                    .load("game-rules", new ClassPathResource("game-rules.yml"))
                    .forEach(sources::addLast);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return new Binder(ConfigurationPropertySources.from(sources)).bindOrCreate("game-rules", GameRules.class);
    }
}
