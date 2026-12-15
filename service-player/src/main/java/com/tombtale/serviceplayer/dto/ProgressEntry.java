package com.tombtale.serviceplayer.dto;

import com.tombtale.serviceplayer.domain.ProgressKind;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * One kind and code's XP and level, read and written alike. The code is the game data's own (ADR 0042).
 */
public record ProgressEntry(
        @NotNull ProgressKind kind,
        @NotNull @Pattern(regexp = CODE_PATTERN) String code,
        @NotNull @Min(0) Long experiencePoints,
        @NotNull @Min(1) Integer level) {

    /** Upper case, digits and underscores, starting with a letter, as {@code ck_character_progress_code} says. */
    public static final String CODE_PATTERN = "^[A-Z][A-Z0-9_]{0,63}$";
}
