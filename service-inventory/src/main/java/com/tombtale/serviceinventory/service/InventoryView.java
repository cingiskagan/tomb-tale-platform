package com.tombtale.serviceinventory.service;

import com.tombtale.serviceinventory.domain.GameRules;
import com.tombtale.serviceinventory.controller.ItemIconController;
import com.tombtale.serviceinventory.domain.EquipmentSlot;
import com.tombtale.serviceinventory.domain.SellShare;
import com.tombtale.serviceinventory.domain.Stat;
import com.tombtale.serviceinventory.domain.ValuedLine;
import com.tombtale.serviceinventory.dto.CharacterInventoryResponse;
import com.tombtale.serviceinventory.dto.InventoryItemResponse;
import com.tombtale.serviceinventory.dto.OwnedSetResponse;
import com.tombtale.serviceinventory.entity.CharacterInventory;
import com.tombtale.serviceinventory.entity.ItemInstance;
import com.tombtale.serviceinventory.entity.ItemSet;
import com.tombtale.serviceinventory.entity.ItemTemplate;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Builds the inventory a read answers with. Stats and set bonuses come from the templates and sets as they are now,
 * so a template's edit reaches every copy without a migration.
 */
@Component
public class InventoryView {

    private final GameRules rules;
    private final SellShare sellShare;

    /** The sell share and what a bonus line is worth come from game-rules.yml. */
    public InventoryView(GameRules rules) {
        this.rules = rules;
        this.sellShare = new SellShare(rules.sellSharePercent());
    }

    /**
     * @param item an item or stack
     * @return what a dealer pays for the whole stack, which the read shows and the sell pays
     */
    public long sellPriceOf(ItemInstance item) {
        return sellShare.payoutFor(item.price());
    }

    /**
     * @param character the character
     * @param items     all of its items, with their templates and sets
     * @return the character's inventory
     */
    public CharacterInventoryResponse build(CharacterInventory character, List<ItemInstance> items) {
        Map<EquipmentSlot, InventoryItemResponse> equipment = items.stream()
                .filter(item -> item.getEquipmentSlot() != null)
                .collect(Collectors.toMap(ItemInstance::getEquipmentSlot, this::toResponse,
                        (first, second) -> first, () -> new EnumMap<>(EquipmentSlot.class)));
        List<InventoryItemResponse> bag = items.stream()
                .filter(item -> item.getBagPosition() != null)
                .sorted(Comparator.comparing(ItemInstance::getBagPosition))
                .map(this::toResponse)
                .toList();
        Map<ItemSet, Long> wornPieces = wornPiecesBySet(items);
        return new CharacterInventoryResponse(character.getPublicId(), character.getCoins(), equipment, bag,
                ownedSets(items, wornPieces), equipmentStats(equipment.values(), wornPieces));
    }

    /** The equipped items' final stats plus every set bonus reached, which combat adds to the character's own. */
    private static Map<Stat, Integer> equipmentStats(
            Collection<InventoryItemResponse> equipped, Map<ItemSet, Long> wornPieces) {
        return Stat.sum(Stream.concat(
                equipped.stream().map(InventoryItemResponse::finalStats),
                wornPieces.entrySet().stream().map(set -> set.getKey().bonusFor(set.getValue()))).toList());
    }

    /** A piece is a template, so two copies of one template count once. */
    private static Map<ItemSet, Long> wornPiecesBySet(List<ItemInstance> items) {
        return items.stream()
                .filter(item -> item.getEquipmentSlot() != null)
                .map(ItemInstance::getTemplate)
                .filter(template -> template.getItemSet() != null)
                .distinct()
                .collect(Collectors.groupingBy(ItemTemplate::getItemSet, Collectors.counting()));
    }

    private static List<OwnedSetResponse> ownedSets(List<ItemInstance> items, Map<ItemSet, Long> wornPieces) {
        return items.stream()
                .map(item -> item.getTemplate().getItemSet())
                .filter(Objects::nonNull)
                .distinct()
                .sorted(Comparator.comparing(ItemSet::getCode))
                .map(set -> new OwnedSetResponse(set.getCode(), set.getName(), wornPieces.getOrDefault(set, 0L),
                        set.getTwoPieceBonus(), set.getThreePieceBonus(), set.getFourPieceBonus()))
                .toList();
    }

    private InventoryItemResponse toResponse(ItemInstance item) {
        ItemTemplate template = item.getTemplate();
        List<ValuedLine> bonus = rules.valued(item.getBonus(), template.getMinLevel());
        return new InventoryItemResponse(
                item.getPublicId(),
                template.getCode(),
                template.getName(),
                template.getItemType(),
                template.getItemSet() == null ? null : template.getItemSet().getCode(),
                template.getWeaponType(),
                template.getMinLevel(),
                ItemIconController.urlOf(template.getIconHash()),
                item.getRarity(),
                bonus,
                Stat.sum(List.of(template.getBaseStats(), ValuedLine.totals(bonus))),
                item.getQuantity(),
                sellPriceOf(item),
                item.getEquipmentSlot(),
                item.getBagPosition());
    }
}
