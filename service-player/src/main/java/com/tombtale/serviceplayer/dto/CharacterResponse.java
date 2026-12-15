package com.tombtale.serviceplayer.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * A character in a player's profile and the admin's player list.
 *
 * @param characterLevel the highest weapon type level, or 1 with none
 */
public record CharacterResponse(
        UUID publicId,
        String name,
        int characterLevel,
        Instant createdAt) {
}
