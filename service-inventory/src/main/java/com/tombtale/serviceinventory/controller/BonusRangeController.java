package com.tombtale.serviceinventory.controller;

import com.tombtale.commons.security.RoleConstants;
import com.tombtale.serviceinventory.domain.GameRules;
import com.tombtale.serviceinventory.domain.ItemType;
import com.tombtale.serviceinventory.domain.Stat;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * What each stat's line is worth at quality 0 and 1, per item type at an item level, for the portal's custom bonus.
 * For {@code platform_admin} only, like the custom items themselves.
 */
@RestController
@RequestMapping("/api/v1/inventory/bonus-ranges")
@RequiredArgsConstructor
@PreAuthorize(RoleConstants.IS_ADMIN)
public class BonusRangeController {

    private final GameRules rules;

    /**
     * @param itemLevel the item level, which is a template's minimum level
     * @return each item type's stats, each with its range before rounding; a stat missing never rolls
     */
    @GetMapping
    public Map<ItemType, Map<Stat, GameRules.Range>> findBonusRanges(@RequestParam @Positive int itemLevel) {
        return Arrays.stream(ItemType.values()).collect(Collectors.toMap(
                Function.identity(),
                type -> rules.rangesOf(type.bonusPool(), itemLevel),
                (first, second) -> first,
                () -> new EnumMap<>(ItemType.class)));
    }
}
