package com.tombtale.serviceinventory.dto;

import com.tombtale.serviceinventory.domain.Stat;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * An item set as the portal shows it. Every field is named after the entity field behind it (ADR 0017).
 *
 * @param publicId        the set's id in the API
 * @param code            its stable key
 * @param name            the name players see
 * @param twoPieceBonus   the stats 2 worn pieces add
 * @param threePieceBonus the stats a third worn piece adds on top
 * @param fourPieceBonus  the stats a fourth worn piece adds on top
 * @param version         what an edit sends back
 * @param createdAt       when it was created
 * @param updatedAt       when it last changed
 */
public record ItemSetResponse(
        UUID publicId,
        String code,
        String name,
        Map<Stat, Integer> twoPieceBonus,
        Map<Stat, Integer> threePieceBonus,
        Map<Stat, Integer> fourPieceBonus,
        Integer version,
        Instant createdAt,
        Instant updatedAt
) {
}
