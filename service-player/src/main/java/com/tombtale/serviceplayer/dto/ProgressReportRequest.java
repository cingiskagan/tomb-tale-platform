package com.tombtale.serviceplayer.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * The game server's report: the totals of every weapon type, skill and passive, under a number it raises each time.
 * The list may be empty, as a new character's is.
 */
public record ProgressReportRequest(
        @NotNull @Min(1) Long reportNumber,
        @NotNull List<@Valid @NotNull ProgressEntry> progress) {
}
