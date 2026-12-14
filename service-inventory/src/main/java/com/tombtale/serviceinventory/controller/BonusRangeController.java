package com.tombtale.serviceinventory.controller;

import com.tombtale.commons.security.RoleConstants;
import com.tombtale.serviceinventory.domain.GameRules;
import com.tombtale.serviceinventory.domain.ItemType;
import com.tombtale.serviceinventory.domain.Stat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The range each stat rolls in, per item type, which the portal shows beside a custom bonus. For
 * {@code platform_admin} only, like the custom items themselves.
 */
@RestController
@RequestMapping("/api/v1/inventory/bonus-ranges")
@PreAuthorize(RoleConstants.IS_ADMIN)
public class BonusRangeController {

    private final Map<ItemType, Map<Stat, GameRules.Range>> rangesByItemType;

    /** The ranges come from game-rules.yml. */
    public BonusRangeController(GameRules rules) {
        this.rangesByItemType = Arrays.stream(ItemType.values()).collect(Collectors.toMap(
                Function.identity(),
                type -> rules.rangesOf(type.bonusPool()),
                (first, second) -> first,
                () -> new EnumMap<>(ItemType.class)));
    }

    /**
     * @return each item type's stats, each with the lowest and highest value a roll gives; a stat missing never rolls
     */
    @GetMapping
    public Map<ItemType, Map<Stat, GameRules.Range>> findBonusRanges() {
        return rangesByItemType;
    }
}
