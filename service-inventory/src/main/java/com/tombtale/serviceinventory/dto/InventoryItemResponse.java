package com.tombtale.serviceinventory.dto;

import com.tombtale.serviceinventory.domain.EquipmentSlot;
import com.tombtale.serviceinventory.domain.ItemType;
import com.tombtale.serviceinventory.domain.Rarity;
import com.tombtale.serviceinventory.domain.Stat;
import com.tombtale.serviceinventory.domain.ValuedLine;
import com.tombtale.serviceinventory.domain.WeaponType;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * One item or stack a character owns, with what its template shows.
 *
 * @param publicId      the item's id, which equipping and moving name
 * @param code          its template's code
 * @param name          its template's name
 * @param itemType      its template's type, which decides the slot it fits
 * @param setCode       its template's set, or null outside a set
 * @param weaponType    a weapon's type, or null for any other item
 * @param minLevel      the level it takes to equip, also the item level
 * @param iconUrl       the path of its template's icon, or null for a generic one
 * @param rarity        its rarity
 * @param bonus         what it rolled, one line per roll, each with its value at the item level
 * @param finalStats    its template's base stats plus its bonus
 * @param quantity      how many copies the stack holds
 * @param sellPrice     what a dealer pays for the whole stack
 * @param equipmentSlot its slot, or null in the bag
 * @param bagPosition   its cell, or null while equipped
 */
public record InventoryItemResponse(
        UUID publicId,
        String code,
        String name,
        ItemType itemType,
        String setCode,
        WeaponType weaponType,
        Integer minLevel,
        String iconUrl,
        Rarity rarity,
        List<ValuedLine> bonus,
        Map<Stat, Integer> finalStats,
        Integer quantity,
        long sellPrice,
        EquipmentSlot equipmentSlot,
        Integer bagPosition
) {
}
