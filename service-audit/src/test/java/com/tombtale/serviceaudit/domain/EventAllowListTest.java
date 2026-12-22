package com.tombtale.serviceaudit.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.tombtale.serviceaudit.exception.UnlistedEventException;

class EventAllowListTest {

    private static final int ARMOR = 7;
    private static final int LEVEL = 4;

    @Test
    void keepsOnlyTheListedFields() {
        Map<String, Object> data = Map.of("purchasePublicId", "p-1", "reason", "UNKNOWN_ITEM_CODE", "note", "x");

        assertThat(EventAllowList.keep("item.grant-rejected", 1, data))
                .containsOnlyKeys("purchasePublicId", "reason");
    }

    /** An equipment change keeps the character, its owner and the stats it adds up to. */
    @Test
    void anEquipmentChangeKeepsItsStats() {
        Map<String, Object> data = Map.of("characterPublicId", "c-1", "playerPublicId", "p-1",
                "equipmentStats", Map.of("ARMOR", ARMOR));

        assertThat(EventAllowList.keep("inventory.changed", 1, data)).isEqualTo(data);
    }

    /** A grabbed item keeps the drop, the character and what it got. */
    @Test
    void aGrantedDropKeepsItsItem() {
        Map<String, Object> data = Map.of("dropId", "d-1", "characterPublicId", "c-1", "itemPublicId", "i-1",
                "itemCode", "KNIFE_BRONZE", "rarity", "BLUE");

        assertThat(EventAllowList.keep("drop.granted", 1, data)).isEqualTo(data);
    }

    /** A level change keeps the character, its owner, its levels and its version. */
    @Test
    void aLevelChangeKeepsItsLevelsAndVersion() {
        Map<String, Object> data = Map.of("characterPublicId", "c-1", "playerPublicId", "p-1",
                "weaponLevels", Map.of("STAFF", LEVEL), "characterLevel", LEVEL, "version", 2);

        assertThat(EventAllowList.keep("character.levels-changed", 1, data)).isEqualTo(data);
    }

    @Test
    void aVersionWithNoListIsRefused() {
        assertThatThrownBy(() -> EventAllowList.keep("player.created", 2, Map.of()))
                .isInstanceOf(UnlistedEventException.class)
                .hasMessage("No allow-list for player.created v2");
    }
}
