package com.tombtale.serviceinventory.service;

import com.tombtale.serviceinventory.domain.GameRules;
import com.tombtale.serviceinventory.domain.CoinReason;
import com.tombtale.serviceinventory.dto.CharacterInventoryResponse;
import com.tombtale.serviceinventory.dto.event.CharacterLevelsChangedPayload;
import com.tombtale.serviceinventory.dto.event.PlayerCreatedPayload;
import com.tombtale.serviceinventory.entity.CharacterInventory;
import com.tombtale.serviceinventory.entity.CoinHistory;
import com.tombtale.serviceinventory.exception.CharacterNotFoundException;
import com.tombtale.serviceinventory.repository.CharacterInventoryRepository;
import com.tombtale.serviceinventory.repository.CoinHistoryRepository;
import com.tombtale.serviceinventory.repository.ItemInstanceRepository;
import com.tombtale.serviceinventory.security.InventoryCaller;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Creates the inventory of every new character, with its starting coins, keeps its levels, and reads it.
 */
@Service
public class CharacterInventoryService {

    private final CharacterInventoryRepository characterInventoryRepository;
    private final CoinHistoryRepository coinHistoryRepository;
    private final ItemInstanceRepository itemInstanceRepository;
    private final InventoryView inventoryView;
    private final long startingCoins;

    /** The starting coins come from game-rules.yml. */
    public CharacterInventoryService(
            CharacterInventoryRepository characterInventoryRepository,
            CoinHistoryRepository coinHistoryRepository,
            ItemInstanceRepository itemInstanceRepository,
            InventoryView inventoryView,
            GameRules rules) {
        this.characterInventoryRepository = characterInventoryRepository;
        this.coinHistoryRepository = coinHistoryRepository;
        this.itemInstanceRepository = itemInstanceRepository;
        this.inventoryView = inventoryView;
        this.startingCoins = rules.startingCoins();
    }

    /**
     * Saves the character's row with the starting coins and their history row, in one transaction.
     * A redelivered event finds the row and adds nothing.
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
