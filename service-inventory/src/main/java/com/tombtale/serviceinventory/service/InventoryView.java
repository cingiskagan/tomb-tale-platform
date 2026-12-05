package com.tombtale.serviceinventory.service;

import com.tombtale.serviceinventory.controller.ItemIconController;
import com.tombtale.serviceinventory.domain.BonusLine;
import com.tombtale.serviceinventory.domain.EquipmentSlot;
import com.tombtale.serviceinventory.domain.SellShare;
import com.tombtale.serviceinventory.domain.Stat;
import com.tombtale.serviceinventory.dto.CharacterInventoryResponse;
import com.tombtale.serviceinventory.dto.InventoryItemResponse;
import com.tombtale.serviceinventory.dto.SetBonusResponse;
import com.tombtale.serviceinventory.entity.CharacterInventory;
import com.tombtale.serviceinventory.entity.ItemInstance;
import com.tombtale.serviceinventory.entity.ItemSet;
import com.tombtale.serviceinventory.entity.ItemTemplate;
import com.tombtale.serviceinventory.repository.ItemTemplateRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Builds the inventory a read answers with. Final stats and set bonuses come from the templates as they are now,
 * so a template's edit reaches every copy without a migration.
 */
@Component
public class InventoryView {

    private final ItemTemplateRepository itemTemplateRepository;
    private final SellShare sellShare;

    /** The sell share comes from {@code inventory.sell-share-percent} in application.yml. */
    public InventoryView(
            ItemTemplateRepository itemTemplateRepository,
            @Value("${inventory.sell-share-percent}") int sellSharePercent) {
        this.itemTemplateRepository = itemTemplateRepository;
        this.sellShare = new SellShare(sellSharePercent);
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
     * @param items     all of its items, with their templates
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
        Set<ItemTemplate> equipped = items.stream()
                .filter(item -> item.getEquipmentSlot() != null)
                .map(ItemInstance::getTemplate)
                .collect(Collectors.toSet());
        List<SetBonusResponse> setBonuses = fullSets(equipped);
        return new CharacterInventoryResponse(character.getPublicId(), character.getCoins(), equipment, bag,
                setBonuses, equipmentStats(equipment.values(), setBonuses));
    }

    /** The equipped items' final stats plus the full sets' bonuses, which combat adds to the character's own. */
    private static Map<Stat, Integer> equipmentStats(
            Collection<InventoryItemResponse> equipped, List<SetBonusResponse> setBonuses) {
        return Stat.sum(Stream.concat(
                equipped.stream().map(InventoryItemResponse::finalStats),
                setBonuses.stream().map(SetBonusResponse::bonus)).toList());
    }

    /** A set is full while every template in it is equipped. */
    private List<SetBonusResponse> fullSets(Set<ItemTemplate> equipped) {
        Set<ItemSet> sets = equipped.stream()
                .map(ItemTemplate::getItemSet)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (sets.isEmpty()) {
            return List.of();
        }
        return itemTemplateRepository.findByItemSetIn(sets).stream()
                .collect(Collectors.groupingBy(ItemTemplate::getItemSet))
                .entrySet().stream()
                .filter(set -> equipped.containsAll(set.getValue()))
                .map(Map.Entry::getKey)
                .sorted(Comparator.comparing(ItemSet::getCode))
                .map(set -> new SetBonusResponse(set.getCode(), set.getName(), set.getBonus()))
                .toList();
    }

    private InventoryItemResponse toResponse(ItemInstance item) {
        ItemTemplate template = item.getTemplate();
        return new InventoryItemResponse(
                item.getPublicId(),
                template.getCode(),
                template.getName(),
                template.getItemType(),
                ItemIconController.urlOf(template.getIconHash()),
                item.getRarity(),
                item.getBonus(),
                Stat.sum(List.of(template.getBaseStats(), BonusLine.totals(item.getBonus()))),
                item.getQuantity(),
                sellPriceOf(item),
                item.getEquipmentSlot(),
                item.getBagPosition());
    }
}
