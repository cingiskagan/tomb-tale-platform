package com.tombtale.serviceinventory.dto.event;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * The data of {@code character.levels-changed}, which service-player sends at every level change.
 *
 * @param characterPublicId the character
 * @param playerPublicId    the player who owns it
 * @param weaponLevels      each weapon type with a row, by service-player's code, to its level
 * @param characterLevel    the character's level
 * @param version           the character's progress version, which only rises
 */
public record CharacterLevelsChangedPayload(
        UUID characterPublicId,
        UUID playerPublicId,
        Map<String, Integer> weaponLevels,
        int characterLevel,
        long version) {

    /** The event type, which is also the routing key. */
    public static final String EVENT_TYPE = "character.levels-changed";

    /** An event that misses a field fails conversion, so it goes to the DLQ with no retry. */
    public CharacterLevelsChangedPayload {
        Objects.requireNonNull(characterPublicId, "characterPublicId");
        Objects.requireNonNull(weaponLevels, "weaponLevels");
    }
}
