package com.tombtale.serviceinventory.domain;

import java.util.Arrays;

/**
 * The kind of weapon a character levels, each taking one item type. Two-handed melee waits for a type of its own.
 */
public enum WeaponType {

    ONE_HANDED_MELEE(ItemType.ONE_HANDED_WEAPON),
    STAFF(ItemType.TWO_HANDED_WEAPON);

    private final ItemType itemType;

    WeaponType(ItemType itemType) {
        this.itemType = itemType;
    }

    /**
     * @param itemType what kind of item a template is
     * @return the weapon type a template of it has, or null if it is no weapon
     */
    public static WeaponType forItemType(ItemType itemType) {
        return Arrays.stream(values()).filter(type -> type.itemType == itemType).findFirst().orElse(null);
    }
}
