package com.tombtale.serviceinventory.dto;

import com.tombtale.serviceinventory.domain.Stat;

import java.util.Map;

/**
 * A set that an item on a stand belongs to, so a player sees its bonuses before owning a piece.
 *
 * @param code            the set's code, which an entry's {@code setCode} names
 * @param name            the set's name
 * @param twoPieceBonus   the stats 2 worn pieces add
 * @param threePieceBonus the stats a third worn piece adds on top
 * @param fourPieceBonus  the stats a fourth worn piece adds on top
 */
public record StandSetResponse(
        String code,
        String name,
        Map<Stat, Integer> twoPieceBonus,
        Map<Stat, Integer> threePieceBonus,
        Map<Stat, Integer> fourPieceBonus
) {
}
