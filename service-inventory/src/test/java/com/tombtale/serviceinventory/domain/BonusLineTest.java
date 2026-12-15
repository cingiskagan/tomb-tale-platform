package com.tombtale.serviceinventory.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

class BonusLineTest {

    private static final int FIRST_DAMAGE = 3;
    private static final int SECOND_DAMAGE = 5;
    private static final int ARMOR = 4;

    @Test
    void aStatsLinesAddUp() {
        assertThat(BonusLine.totals(List.of(
                new BonusLine(Stat.DAMAGE, FIRST_DAMAGE),
                new BonusLine(Stat.ARMOR, ARMOR),
                new BonusLine(Stat.DAMAGE, SECOND_DAMAGE))))
                .containsOnly(entry(Stat.DAMAGE, FIRST_DAMAGE + SECOND_DAMAGE), entry(Stat.ARMOR, ARMOR));
    }

    @Test
    void noLinesHaveNoTotals() {
        assertThat(BonusLine.totals(List.of())).isEmpty();
    }
}
