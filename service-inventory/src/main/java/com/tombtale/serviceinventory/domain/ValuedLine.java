package com.tombtale.serviceinventory.domain;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * A bonus line as a read shows it, with the value its quality gives at the item's level. The value is never stored.
 *
 * @param stat    the stat it adds to
 * @param quality the stored quality
 * @param value   how much it adds now, at least 1
 */
public record ValuedLine(Stat stat, BigDecimal quality, int value) {

    /**
     * @param lines a bonus
     * @return each stat's total over the lines, and no entry for a stat no line has
     */
    public static Map<Stat, Integer> totals(List<ValuedLine> lines) {
        return lines.stream().collect(Collectors.toMap(
                ValuedLine::stat, ValuedLine::value, Integer::sum, () -> new EnumMap<>(Stat.class)));
    }
}
