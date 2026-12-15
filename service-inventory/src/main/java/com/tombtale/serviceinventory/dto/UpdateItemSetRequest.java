package com.tombtale.serviceinventory.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * Every field of a set that may change. The code never does.
 *
 * @param name            the name players see
 * @param twoPieceBonus   stat names with the values 2 worn pieces add
 * @param threePieceBonus stat names with the values a third piece adds on top
 * @param fourPieceBonus  stat names with the values a fourth piece adds on top
 * @param version         the version the edit started from. A stale one answers 409
 */
public record UpdateItemSetRequest(
        @NotBlank(message = "name is required")
        @Size(max = 100, message = "name is at most 100 characters")
        String name,

        @NotNull(message = "twoPieceBonus is required")
        Map<String, @NotNull(message = "a stat needs a value") Integer> twoPieceBonus,

        @NotNull(message = "threePieceBonus is required")
        Map<String, @NotNull(message = "a stat needs a value") Integer> threePieceBonus,

        @NotNull(message = "fourPieceBonus is required")
        Map<String, @NotNull(message = "a stat needs a value") Integer> fourPieceBonus,

        @NotNull(message = "version is required")
        Integer version
) {
}
