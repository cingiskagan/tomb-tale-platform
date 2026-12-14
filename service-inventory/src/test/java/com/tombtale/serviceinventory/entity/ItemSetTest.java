package com.tombtale.serviceinventory.entity;

import com.tombtale.serviceinventory.domain.Stat;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ItemSetTest {

    private static final int TWO_PIECE_HP = 10;
    private static final int THREE_PIECE_HP = 5;
    private static final int THREE_PIECE_STAMINA = 10;
    private static final int TWO_PIECES = 2;
    private static final int THREE_PIECES = 3;
    private static final int FOUR_PIECES = 4;

    private final ItemSet set = ItemSet.builder()
            .code("RAGGED_SET")
            .name("Ragged")
            .twoPieceBonus(Map.of(Stat.MAX_HP, TWO_PIECE_HP))
            .threePieceBonus(Map.of(Stat.MAX_STAMINA, THREE_PIECE_STAMINA, Stat.MAX_HP, THREE_PIECE_HP))
            .fourPieceBonus(Map.of(Stat.STAMINA_REGENERATION, 1))
            .build();

    /** One worn piece reaches no bonus. */
    @Test
    void onePieceReachesNothing() {
        assertThat(set.bonusFor(1)).isEmpty();
    }

    /** Two pieces reach the 2-piece bonus alone. */
    @Test
    void twoPiecesReachTheTwoPieceBonus() {
        assertThat(set.bonusFor(TWO_PIECES)).containsExactlyInAnyOrderEntriesOf(Map.of(Stat.MAX_HP, TWO_PIECE_HP));
    }

    /** Three pieces add the 3-piece bonus to the 2-piece one, summing a stat both name. */
    @Test
    void threePiecesAddTheirBonusToTheTwoPieceOne() {
        assertThat(set.bonusFor(THREE_PIECES)).containsExactlyInAnyOrderEntriesOf(
                Map.of(Stat.MAX_HP, TWO_PIECE_HP + THREE_PIECE_HP, Stat.MAX_STAMINA, THREE_PIECE_STAMINA));
    }

    /** Four pieces reach all three bonuses. */
    @Test
    void fourPiecesReachEveryBonus() {
        assertThat(set.bonusFor(FOUR_PIECES)).containsExactlyInAnyOrderEntriesOf(Map.of(
                Stat.MAX_HP, TWO_PIECE_HP + THREE_PIECE_HP,
                Stat.MAX_STAMINA, THREE_PIECE_STAMINA,
                Stat.STAMINA_REGENERATION, 1));
    }
}
