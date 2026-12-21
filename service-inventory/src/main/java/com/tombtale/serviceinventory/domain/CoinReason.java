package com.tombtale.serviceinventory.domain;

/**
 * Why a character's coins changed. Every coin history row names one.
 */
public enum CoinReason {

    /** The coins every new character starts with. */
    STARTING_COINS,

    /** The price of an item bought from a dealer, under the buy's trade id. */
    DEALER_BUY,

    /** What a dealer paid for an item, under the sell's trade id. */
    DEALER_SELL,

    /** The coins a purchase of a gift code gave, under the purchase's id. */
    GIFT,

    /** The coins of a killed enemy, under the drop's id. */
    DROP
}
