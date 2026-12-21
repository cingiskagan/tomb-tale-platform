package com.tombtale.serviceinventory.dto;

import java.util.List;

/**
 * A dealer's stand as the portal and the game show it, priced at read time.
 *
 * @param code    the dealer's code
 * @param name    the dealer's name
 * @param entries what it sells, oldest entry first. A retired dealer sells nothing
 * @param sets    every set its entries belong to, by code
 */
public record StandResponse(
        String code,
        String name,
        List<StandEntryResponse> entries,
        List<StandSetResponse> sets
) {
}
