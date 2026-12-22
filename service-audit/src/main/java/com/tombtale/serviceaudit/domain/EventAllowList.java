package com.tombtale.serviceaudit.domain;

import com.tombtale.serviceaudit.exception.UnlistedEventException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * The data fields {@code events} keeps, per event type and version. A field a producer adds later stays out
 * until someone lists it here, because {@code events} keeps everything forever (log policy).
 */
public final class EventAllowList {

    private static final String PLAYER_PUBLIC_ID = "playerPublicId";

    private static final String CHARACTER_PUBLIC_ID = "characterPublicId";

    private static final Set<String> ITEM_TEMPLATE_FIELDS = Set.of("itemTemplatePublicId", "code", "name", "itemType",
            "weaponType", "minLevel", "price", "baseStats", "assetKey", "iconHash", "itemSetPublicId", "retired", "version", "updatedBy");

    private static final Set<String> ITEM_SET_FIELDS = Set.of("itemSetPublicId", "code", "name", "twoPieceBonus",
            "threePieceBonus", "fourPieceBonus", "version", "updatedBy");

    private static final Map<Key, Set<String>> FIELDS = Map.ofEntries(
            Map.entry(new Key("player.created", 1), Set.of(PLAYER_PUBLIC_ID, CHARACTER_PUBLIC_ID)),
            Map.entry(new Key("purchase.created", 1), Set.of("purchasePublicId", PLAYER_PUBLIC_ID, "itemCode", "quantity")),
            Map.entry(new Key("item.granted", 1), Set.of("purchasePublicId")),
            Map.entry(new Key("item.grant-rejected", 1), Set.of("purchasePublicId", "reason")),
            Map.entry(new Key("drop.granted", 1),
                    Set.of("dropId", CHARACTER_PUBLIC_ID, "itemPublicId", "itemCode", "rarity")),
            Map.entry(new Key("item-template.created", 1), ITEM_TEMPLATE_FIELDS),
            Map.entry(new Key("item-template.updated", 1), ITEM_TEMPLATE_FIELDS),
            Map.entry(new Key("item-template.retired", 1), ITEM_TEMPLATE_FIELDS),
            Map.entry(new Key("item-set.created", 1), ITEM_SET_FIELDS),
            Map.entry(new Key("item-set.updated", 1), ITEM_SET_FIELDS),
            Map.entry(new Key("inventory.changed", 1), Set.of(CHARACTER_PUBLIC_ID, PLAYER_PUBLIC_ID, "equipmentStats")),
            Map.entry(new Key("character.levels-changed", 1),
                    Set.of(CHARACTER_PUBLIC_ID, PLAYER_PUBLIC_ID, "weaponLevels", "characterLevel", "version")));

    private EventAllowList() {
    }

    /**
     * Copies the listed fields of an event's data, in their order.
     *
     * @param eventType    the event's type
     * @param eventVersion the event's version
     * @param data         the data as the producer sent it
     * @return the listed fields the data carries
     * @throws UnlistedEventException if the type and version have no list
     */
    public static Map<String, Object> keep(String eventType, int eventVersion, Map<String, Object> data) {
        Set<String> listed = FIELDS.get(new Key(eventType, eventVersion));
        if (listed == null) {
            throw new UnlistedEventException(eventType, eventVersion);
        }
        // Not Collectors.toMap, which refuses a null value.
        return data.entrySet().stream()
                .filter(field -> listed.contains(field.getKey()))
                .collect(LinkedHashMap::new, (kept, field) -> kept.put(field.getKey(), field.getValue()), Map::putAll);
    }

    private record Key(String eventType, int eventVersion) {
    }
}
