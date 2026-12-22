package com.tombtale.serviceinventory.service;

import com.tombtale.serviceinventory.domain.BagCells;
import com.tombtale.serviceinventory.domain.CoinReason;
import com.tombtale.serviceinventory.domain.DropRules;
import com.tombtale.serviceinventory.domain.GameRules;
import com.tombtale.serviceinventory.domain.ItemType;
import com.tombtale.serviceinventory.domain.Rarity;
import com.tombtale.serviceinventory.dto.DropRulesResponse;
import com.tombtale.serviceinventory.dto.DroppableItemResponse;
import com.tombtale.serviceinventory.dto.event.DropCollectedPayload;
import com.tombtale.serviceinventory.entity.CharacterInventory;
import com.tombtale.serviceinventory.entity.CoinHistory;
import com.tombtale.serviceinventory.entity.ItemDrop;
import com.tombtale.serviceinventory.entity.ItemInstance;
import com.tombtale.serviceinventory.entity.ItemTemplate;
import com.tombtale.serviceinventory.exception.CharacterNotFoundException;
import com.tombtale.serviceinventory.repository.CharacterInventoryRepository;
import com.tombtale.serviceinventory.repository.CoinHistoryRepository;
import com.tombtale.serviceinventory.repository.ItemDropRepository;
import com.tombtale.serviceinventory.repository.ItemInstanceRepository;
import com.tombtale.serviceinventory.repository.ItemTemplateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Optional;
import java.util.random.RandomGenerator;

/**
 * Gives a character what an enemy dropped. The game server rolls the drop with the rules this service answers, and
 * inventory rolls only the item's bonus, when the item is grabbed (ADR 0047).
 */
@Service
@RequiredArgsConstructor
public class DropService {

    private final CharacterInventoryRepository characterInventoryRepository;
    private final ItemTemplateRepository itemTemplateRepository;
    private final ItemInstanceRepository itemInstanceRepository;
    private final ItemDropRepository itemDropRepository;
    private final CoinHistoryRepository coinHistoryRepository;
    private final GameRules rules;
    private final RandomGenerator random = new SecureRandom();

    /**
     * @return the rates in game-rules.yml, and every template that isn't retired
     */
    @Transactional(readOnly = true)
    public DropRulesResponse findRules() {
        DropRules drops = rules.drops();
        return new DropRulesResponse(drops.coinsPerLevel(), drops.itemChancePercent(), drops.rarityPercent(),
                drops.maxCoins(),
                itemTemplateRepository.findByRetiredFalseOrderByCode().stream().map(DropService::toDroppable).toList());
    }

    /**
     * Pays the coins or makes the item, once per {@code dropId}. The bag's size doesn't stop a drop.
     *
     * @param drop the data of the delivered {@code drop.collected}
     * @return the grabbed item, the first one for a repeat, or empty for coins
     * @throws AmqpRejectAndDontRequeueException for a drop that no retry can fix
     * @throws CharacterNotFoundException        if inventory doesn't know the character yet
     */
    @Transactional
    public Optional<ItemDrop> grant(DropCollectedPayload drop) {
        if (!drop.isComplete()) {
            throw new AmqpRejectAndDontRequeueException("A drop has its ids, and either coins or an item: " + drop);
        }
        CharacterInventory character = characterInventoryRepository.findByPublicIdForUpdate(drop.characterPublicId())
                .orElseThrow(() -> new CharacterNotFoundException(drop.characterPublicId()));
        if (drop.coins() != null) {
            payCoins(character, drop);
            return Optional.empty();
        }
        return Optional.of(itemDropRepository.findByDropId(drop.dropId()).orElseGet(() -> makeItem(character, drop)));
    }

    private void payCoins(CharacterInventory character, DropCollectedPayload drop) {
        if (drop.coins() < 1 || drop.coins() > rules.drops().maxCoins()) {
            throw new AmqpRejectAndDontRequeueException("A drop pays 1 to " + rules.drops().maxCoins() + " coins: " + drop);
        }
        if (coinHistoryRepository.existsByCharacterInventoryAndReference(character, drop.dropId())) {
            return;
        }
        character.setCoins(Math.addExact(character.getCoins(), drop.coins()));
        coinHistoryRepository.save(CoinHistory.builder()
                .characterInventory(character)
                .amount(drop.coins())
                .reason(CoinReason.DROP)
                .reference(drop.dropId())
                .build());
    }

    private ItemDrop makeItem(CharacterInventory character, DropCollectedPayload drop) {
        ItemTemplate template = itemTemplateRepository.findByCode(drop.itemCode())
                .filter(found -> !found.isRetired())
                .orElseThrow(() -> new AmqpRejectAndDontRequeueException("No active template has the code: " + drop));
        if (!template.getItemType().comesIn(drop.rarity())) {
            throw new AmqpRejectAndDontRequeueException("Jewelry is never gray: " + drop);
        }
        ItemInstance item = itemInstanceRepository.save(ItemInstance.builder()
                .characterInventory(character)
                .template(template)
                .rarity(drop.rarity())
                .bonus(rules.roll(template.getItemType().bonusPool(), drop.rarity(), random))
                .quantity(1)
                .bagPosition(BagCells.free(itemInstanceRepository.findBagPositions(character)).nextInt())
                .build());
        return itemDropRepository.save(ItemDrop.builder()
                .dropId(drop.dropId())
                .characterId(character.getPublicId())
                .itemId(item.getPublicId())
                .itemCode(template.getCode())
                .rarity(drop.rarity())
                .build());
    }

    private static DroppableItemResponse toDroppable(ItemTemplate template) {
        return new DroppableItemResponse(template.getCode(), template.getName(), template.getItemType(),
                template.getMinLevel(), lowestRarityOf(template.getItemType()));
    }

    private static Rarity lowestRarityOf(ItemType type) {
        return Arrays.stream(Rarity.values()).filter(type::comesIn).findFirst().orElseThrow();
    }
}
