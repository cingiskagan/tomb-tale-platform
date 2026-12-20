package com.tombtale.serviceinventory.service;

import com.tombtale.serviceinventory.domain.CoinReason;
import com.tombtale.serviceinventory.domain.EquipmentSlot;
import com.tombtale.serviceinventory.domain.GameRules;
import com.tombtale.serviceinventory.domain.ItemType;
import com.tombtale.serviceinventory.domain.Rarity;
import com.tombtale.serviceinventory.dto.CharacterInventoryResponse;
import com.tombtale.serviceinventory.dto.event.CharacterLevelsChangedPayload;
import com.tombtale.serviceinventory.dto.event.PlayerCreatedPayload;
import com.tombtale.serviceinventory.entity.CharacterInventory;
import com.tombtale.serviceinventory.entity.CoinHistory;
import com.tombtale.serviceinventory.entity.ItemInstance;
import com.tombtale.serviceinventory.entity.ItemTemplate;
import com.tombtale.serviceinventory.exception.CharacterNotFoundException;
import com.tombtale.serviceinventory.repository.CharacterInventoryRepository;
import com.tombtale.serviceinventory.repository.CoinHistoryRepository;
import com.tombtale.serviceinventory.repository.ItemInstanceRepository;
import com.tombtale.serviceinventory.repository.ItemTemplateRepository;
import com.tombtale.serviceinventory.security.InventoryCaller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Creates the inventory of every new character, with its starting coins and outfit, keeps its levels, and reads it.
 */
@Service
public class CharacterInventoryService {

    private static final Logger LOG = LoggerFactory.getLogger(CharacterInventoryService.class);
    /** Every level of a new character, overall and in each weapon type. */
    private static final int NEW_CHARACTER_LEVEL = 1;

    private final CharacterInventoryRepository characterInventoryRepository;
    private final CoinHistoryRepository coinHistoryRepository;
    private final ItemInstanceRepository itemInstanceRepository;
    private final ItemTemplateRepository itemTemplateRepository;
    private final InventoryView inventoryView;
    private final long startingCoins;
    private final List<String> startingOutfit;

    /** The starting coins and outfit come from game-rules.yml. */
    public CharacterInventoryService(
            CharacterInventoryRepository characterInventoryRepository,
            CoinHistoryRepository coinHistoryRepository,
            ItemInstanceRepository itemInstanceRepository,
            ItemTemplateRepository itemTemplateRepository,
            InventoryView inventoryView,
            GameRules rules) {
        this.characterInventoryRepository = characterInventoryRepository;
        this.coinHistoryRepository = coinHistoryRepository;
        this.itemInstanceRepository = itemInstanceRepository;
        this.itemTemplateRepository = itemTemplateRepository;
        this.inventoryView = inventoryView;
        this.startingCoins = rules.startingCoins();
        this.startingOutfit = rules.startingOutfit();
    }

    /**
     * Saves the character's row with the starting coins and their history row, and equips the starting outfit,
     * in one transaction. A redelivered event finds the row and adds nothing.
     *
     * @param player the data of the delivered {@code player.created}
     */
    @Transactional
    public void createInventory(PlayerCreatedPayload player) {
        if (characterInventoryRepository.existsByPublicId(player.characterPublicId())) {
            return;
        }
        CharacterInventory inventory = characterInventoryRepository.save(CharacterInventory.builder()
                .publicId(player.characterPublicId())
                .playerId(player.playerPublicId())
                .coins(startingCoins)
                .build());
        // The reference is the character itself, so the history refuses a second start.
        coinHistoryRepository.save(CoinHistory.builder()
                .characterInventory(inventory)
                .amount(startingCoins)
                .reason(CoinReason.STARTING_COINS)
                .reference(inventory.getPublicId())
                .build());
        dress(inventory);
    }

    /**
     * Puts each outfit template, gray and with no lines, in the first free slot that takes it. One that is missing,
     * retired or that a new character can't wear is skipped, so a catalog mistake never blocks a new character.
     */
    private void dress(CharacterInventory character) {
        Set<EquipmentSlot> taken = EnumSet.noneOf(EquipmentSlot.class);
        for (String code : startingOutfit) {
            Optional<ItemTemplate> template = itemTemplateRepository.findByCode(code).filter(found -> !found.isRetired());
            if (template.isEmpty()) {
                LOG.warn("A new character goes without {}, which the catalog lacks or has retired", code);
                continue;
            }
            Optional<EquipmentSlot> slot = freeSlot(template.get(), taken);
            if (slot.isEmpty()) {
                LOG.warn("A new character goes without {}, which it can't wear", code);
                continue;
            }
            taken.add(slot.get());
            if (template.get().getItemType() == ItemType.TWO_HANDED_WEAPON) {
                taken.add(EquipmentSlot.OFF_HAND);
            }
            itemInstanceRepository.save(ItemInstance.builder()
                    .characterInventory(character)
                    .template(template.get())
                    .quantity(ItemType.EQUIPMENT_STACK_SIZE)
                    .equipmentSlot(slot.get())
                    .build());
        }
    }

    /** None for gray jewelry or a level above 1, and a two-handed weapon needs the off hand free as well. */
    private static Optional<EquipmentSlot> freeSlot(ItemTemplate template, Set<EquipmentSlot> taken) {
        ItemType type = template.getItemType();
        if (!type.comesIn(Rarity.GRAY) || template.getMinLevel() > NEW_CHARACTER_LEVEL
                || type == ItemType.TWO_HANDED_WEAPON && taken.contains(EquipmentSlot.OFF_HAND)) {
            return Optional.empty();
        }
        return Arrays.stream(EquipmentSlot.values())
                .filter(slot -> slot.takes(type) && !taken.contains(slot))
                .findFirst();
    }

    /**
     * Keeps the event's levels if its version is newer than the copy's, under the character's lock.
     *
     * @param levels the data of the delivered {@code character.levels-changed}
     * @throws CharacterNotFoundException if the character has no inventory yet, so the delivery is retried
     */
    @Transactional
    public void applyLevels(CharacterLevelsChangedPayload levels) {
        characterInventoryRepository.findByPublicIdForUpdate(levels.characterPublicId())
                .orElseThrow(() -> new CharacterNotFoundException(levels.characterPublicId()))
                .applyLevels(levels.version(), levels.weaponLevels(), levels.characterLevel());
    }

    /**
     * @param characterId the character
     * @param caller      who asks
     * @return the character's coins, equipment and bag
     * @throws CharacterNotFoundException if inventory doesn't know the character
     */
    @Transactional(readOnly = true)
    public CharacterInventoryResponse findInventory(UUID characterId, InventoryCaller caller) {
        CharacterInventory character = characterInventoryRepository.findByPublicId(characterId)
                .orElseThrow(() -> new CharacterNotFoundException(characterId));
        caller.checkMayRead(character);
        return inventoryView.build(character, itemInstanceRepository.findByCharacterInventory(character));
    }
}
