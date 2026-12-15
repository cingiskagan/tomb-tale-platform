package com.tombtale.serviceplayer.dto;

import jakarta.validation.constraints.Pattern;

/**
 * A character's two passive slots and its free slot, each a code or null when empty; the two passives differ.
 * The game server checks what is unlocked: the platform keeps the codes as sent.
 */
public record Loadout(
        @Pattern(regexp = ProgressEntry.CODE_PATTERN) String firstPassive,
        @Pattern(regexp = ProgressEntry.CODE_PATTERN) String secondPassive,
        @Pattern(regexp = ProgressEntry.CODE_PATTERN) String freeSlot) {
}
