package com.tombtale.serviceinventory.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

class ValuedLineTest {

    private static final int FIRST_DAMAGE = 3;
    private static final int SECOND_DAMAGE = 5;
    private static final int ARMOR = 4;

    @Test
    void aStatsLinesAddUp() {
        assertThat(ValuedLine.totals(List.of(
                new ValuedLine(Stat.DAMAGE, BigDecimal.ONE, FIRST_DAMAGE),
                new ValuedLine(Stat.ARMOR, BigDecimal.ONE, ARMOR),
                new ValuedLine(Stat.DAMAGE, BigDecimal.ONE, SECOND_DAMAGE))))
                .containsOnly(entry(Stat.DAMAGE, FIRST_DAMAGE + SECOND_DAMAGE), entry(Stat.ARMOR, ARMOR));
    }

    @Test
    void noLinesHaveNoTotals() {
        assertThat(ValuedLine.totals(List.of())).isEmpty();
    }
}
