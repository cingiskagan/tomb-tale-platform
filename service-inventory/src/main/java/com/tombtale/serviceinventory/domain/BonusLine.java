package com.tombtale.serviceinventory.domain;

import java.math.BigDecimal;

/**
 * One roll of an item's bonus, as it is stored. A stat can roll more than once, and each roll is a line of its own.
 *
 * @param stat    the stat it adds to
 * @param quality how good the roll is, from 0 to 1. A custom stand item's may pass 1
 */
public record BonusLine(Stat stat, BigDecimal quality) {
}
