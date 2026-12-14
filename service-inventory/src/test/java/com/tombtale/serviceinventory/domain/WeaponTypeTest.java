package com.tombtale.serviceinventory.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WeaponTypeTest {

    /** Each weapon item type has its own weapon type, and no other item type has one. */
    @Test
    void onlyTheTwoWeaponItemTypesHaveAWeaponType() {
        assertThat(ItemType.values()).extracting(WeaponType::forItemType).containsExactly(
                WeaponType.ONE_HANDED_MELEE, WeaponType.STAFF, null, null, null, null, null, null, null);
    }
}
