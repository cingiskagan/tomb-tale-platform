package com.tombtale.serviceinventory.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

/**
 * One line of a custom entry's bonus. Inventory checks the stat name. A quality may pass 1, so testers can try
 * extremes.
 *
 * @param stat    the stat's name
 * @param quality how good the line is, from 0, where 1 is the best a roll gives
 */
public record BonusLineRequest(
        @NotBlank(message = "a bonus line needs a stat")
        String stat,

        @NotNull(message = "a bonus line needs a quality")
        @PositiveOrZero(message = "a bonus quality must not be negative")
        @Digits(integer = 4, fraction = 4, message = "a bonus quality is below 10000, with at most 4 decimals")
        BigDecimal quality
) {
}
