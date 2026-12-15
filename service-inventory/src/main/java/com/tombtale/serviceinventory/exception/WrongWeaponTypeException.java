package com.tombtale.serviceinventory.exception;

import com.tombtale.serviceinventory.domain.ItemType;
import com.tombtale.serviceinventory.domain.WeaponType;

/**
 * A new template's weapon type does not fit its item type. Answers 400.
 */
public class WrongWeaponTypeException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * @param itemType   the template's item type
     * @param weaponType the weapon type it was given, or null
     */
    public WrongWeaponTypeException(ItemType itemType, WeaponType weaponType) {
        super(WeaponType.forItemType(itemType) == null
                ? "An item of type " + itemType + " takes no weapon type"
                : "An item of type " + itemType + " needs the weapon type " + WeaponType.forItemType(itemType)
                        + (weaponType == null ? "" : ", not " + weaponType));
    }
}
