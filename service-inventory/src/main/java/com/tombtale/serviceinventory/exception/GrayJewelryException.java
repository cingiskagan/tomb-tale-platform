package com.tombtale.serviceinventory.exception;

/**
 * A stand entry names a gray amulet or ring. Answers 400.
 */
public class GrayJewelryException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** The message names both types, so it takes no argument. */
    public GrayJewelryException() {
        super("An amulet or a ring is never gray");
    }
}
