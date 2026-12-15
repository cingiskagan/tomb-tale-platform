package com.tombtale.serviceinventory.domain;

/**
 * The pools an item type's bonus rolls from. {@code game-rules.yml} names each pool's stats.
 */
public enum BonusPool {

    /** One-handed and two-handed weapons. */
    WEAPON,

    /** Armor pieces and shields. */
    ARMOR_PIECE,

    /** Amulets and rings. */
    JEWELRY
}
