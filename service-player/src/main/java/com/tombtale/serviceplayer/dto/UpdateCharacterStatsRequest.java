package com.tombtale.serviceplayer.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * The rows an admin sets. Each listed kind and code is set or created, and the others are left as they are.
 */
public record UpdateCharacterStatsRequest(@NotEmpty List<@Valid @NotNull ProgressEntry> progress) {
}
