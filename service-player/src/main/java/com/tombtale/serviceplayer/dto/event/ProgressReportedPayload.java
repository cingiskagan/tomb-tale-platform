package com.tombtale.serviceplayer.dto.event;

import com.tombtale.serviceplayer.dto.ProgressEntry;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

/**
 * The data of {@code character.progress-reported}, which the game server sends on {@code game.events} (ADR 0044).
 *
 * @param sessionId    the id the server made when the player joined
 * @param reportNumber rises with each report of the session, from 1
 * @param gains        each row's XP gained since the join and its level now, every row of the session's earlier reports included
 */
public record ProgressReportedPayload(
        @NotNull UUID playerPublicId,
        @NotNull UUID characterPublicId,
        @NotNull UUID sessionId,
        @NotNull @Min(1) Long reportNumber,
        @NotNull List<@Valid @NotNull ProgressEntry> gains) {

    /** The event type, which is also the routing key. */
    public static final String EVENT_TYPE = "character.progress-reported";
}
