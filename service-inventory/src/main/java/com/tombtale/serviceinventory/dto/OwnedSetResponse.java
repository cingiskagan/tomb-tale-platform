package com.tombtale.serviceinventory.dto;

import com.tombtale.serviceinventory.domain.Stat;

import java.util.Map;

/**
 * A set the character owns a piece of, worn or in the bag, with every bonus, so the client can preview a change.
 *
 * @param code            the set's code
 * @param name            the set's name
 * @param wornPieces      how many of its templates the character wears
 * @param twoPieceBonus   the stats 2 worn pieces add
 * @param threePieceBonus the stats a third worn piece adds on top
 * @param fourPieceBonus  the stats a fourth worn piece adds on top
 */
public record OwnedSetResponse(
        String code,
        String name,
        long wornPieces,
        Map<Stat, Integer> twoPieceBonus,
        Map<Stat, Integer> threePieceBonus,
        Map<Stat, Integer> fourPieceBonus
) {
}
