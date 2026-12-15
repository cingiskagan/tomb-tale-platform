package com.tombtale.serviceplayer.dto.event;

import java.util.SortedMap;
import java.util.UUID;

/**
 * The data of {@code character.levels-changed}: a character's weapon levels and character level after a change.
 *
 * @param characterPublicId the character
 * @param playerPublicId    the player who owns it
 * @param weaponLevels      each weapon type with a row, by code, to its level
 * @param characterLevel    the highest weapon level, or 1 with none
 * @param version           the character's progress version after the change; a consumer keeps the highest
 */
public record CharacterLevelsChangedPayload(
        UUID characterPublicId,
        UUID playerPublicId,
        SortedMap<String, Integer> weaponLevels,
        int characterLevel,
        long version) {

    /** The event type, which is also the routing key. */
    public static final String EVENT_TYPE = "character.levels-changed";

    /** The version of this payload. */
    public static final int EVENT_VERSION = 1;
}
