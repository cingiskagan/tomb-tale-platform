package com.tombtale.serviceinventory.exception;

import com.tombtale.serviceinventory.domain.WeaponType;

/**
 * The character's level is below the item's minimum level. Answers 409.
 */
public class LevelTooLowException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * @param weaponType the weapon type whose level counts, or null if the character level counts
     * @param needed     the item's minimum level
     * @param has        the level that counts
     */
    public LevelTooLowException(WeaponType weaponType, int needed, int has) {
        super("The item needs " + (weaponType == null ? "character level" : weaponType + " level")
                + " " + needed + ", and the character has " + has);
    }
}
