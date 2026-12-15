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
import java.util.Arrays;
import java.util.EnumSet;
import java.util.IntSummaryStatistics;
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
class GameRulesTest {

    /** Enough red rolls that every jewelry stat reaches both ends of its range. */
    private static final int ROLLS = 2000;
    private static final long SEED = 20_261_112L;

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

    /** A lucky red weapon draws the same stat five times. */
    @Test
    void aStatCanRollMoreThanOnce() {
        RandomGenerator alwaysTheLowest = () -> 0L;

        assertThat(rules.roll(BonusPool.WEAPON, Rarity.RED, alwaysTheLowest))
                .hasSize(Rarity.RED.bonusCount())
                .containsOnly(new BonusLine(Stat.DAMAGE, rules.ranges().get(Stat.DAMAGE).min()));
    }

    @ParameterizedTest
    @EnumSource(BonusPool.class)
    void eachValueFallsWithinItsRangeAndReachesBothEnds(BonusPool pool) {
        Map<Stat, IntSummaryStatistics> rolled = Stream.generate(() -> rules.roll(pool, Rarity.RED, random))
                .limit(ROLLS)
                .flatMap(List::stream)
                .collect(Collectors.groupingBy(BonusLine::stat, Collectors.summarizingInt(BonusLine::value)));

        assertThat(rolled.keySet()).isEqualTo(rules.pools().get(pool));
        rules.rangesOf(pool).forEach((stat, range) -> {
            assertThat(rolled.get(stat).getMin()).as("%s min", stat).isEqualTo(range.min());
            assertThat(rolled.get(stat).getMax()).as("%s max", stat).isEqualTo(range.max());
        });
    }

    /** A range that ends at the largest int still rolls, and reaches both of its ends. */
    @Test
    void aRangeUpToTheLargestIntRolls() {
        GameRules.Range widest = new GameRules.Range(Integer.MAX_VALUE - 1, Integer.MAX_VALUE);

        assertThat(Stream.generate(() -> widest.roll(random)).limit(ROLLS))
                .containsOnly(Integer.MAX_VALUE - 1, Integer.MAX_VALUE);
    }

    /** Startup stops on a bad range, an unknown stat, a pool stat with no range or a number out of bounds. */
    @ParameterizedTest
    @CsvSource({
            "game-rules.ranges.DAMAGE.min, 9",
            "game-rules.ranges.DAMAGE.min, 0",
            "game-rules.ranges.GOLD_FIND.min, 1",
            "game-rules.pools.WEAPON[0], GOLD_FIND",
            "game-rules.starting-coins, -1",
            "game-rules.bag-cells, 0",
            "game-rules.sell-share-percent, 101"
    })
    void aBadValueIsRefused(String key, String value) {
        assertThatThrownBy(() -> bind(Map.of(key, value))).isInstanceOf(BindException.class);
    }

    /** A pool that names a stat no range covers stops startup. */
    @Test
    void aPoolStatWithNoRangeIsRefused() {
        Map<Stat, GameRules.Range> withoutDamage = rules.rangesOf(BonusPool.ARMOR_PIECE);

        assertThatThrownBy(() -> new GameRules(0L, 1, 0, rules.pools(), withoutDamage))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no range");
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
