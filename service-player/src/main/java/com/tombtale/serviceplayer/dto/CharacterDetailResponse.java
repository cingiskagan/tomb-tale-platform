package com.tombtale.serviceplayer.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A character with every progress row, as the game server and the admin's stats dialog read it.
 *
 * @param progress the rows by kind and then code; a code with none is at level 1 with no XP
 * @param loadout  the passive and free slots, each null when empty
 */
public record CharacterDetailResponse(
        UUID publicId,
        String name,
        int characterLevel,
        List<ProgressEntry> progress,
        Loadout loadout,
        Instant createdAt) {
}
