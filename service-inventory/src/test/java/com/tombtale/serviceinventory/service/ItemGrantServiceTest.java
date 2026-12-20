package com.tombtale.serviceinventory.service;

import com.tombtale.serviceinventory.config.JpaConfig;
import com.tombtale.serviceinventory.domain.BonusLine;
import com.tombtale.serviceinventory.domain.CoinReason;
import com.tombtale.serviceinventory.domain.GameRules;
import com.tombtale.serviceinventory.domain.ItemGrantOutcome;
import com.tombtale.serviceinventory.domain.ItemType;
import com.tombtale.serviceinventory.domain.Rarity;
import com.tombtale.serviceinventory.domain.Stat;
import com.tombtale.serviceinventory.dto.event.PurchaseCreatedPayload;
import com.tombtale.serviceinventory.entity.CharacterInventory;
import com.tombtale.serviceinventory.entity.ItemGrant;
import com.tombtale.serviceinventory.entity.ItemInstance;
import com.tombtale.serviceinventory.entity.ItemTemplate;
import com.tombtale.serviceinventory.repository.CharacterInventoryRepository;
import com.tombtale.serviceinventory.repository.CoinHistoryRepository;
import com.tombtale.serviceinventory.repository.ItemGrantRepository;
import com.tombtale.serviceinventory.repository.ItemInstanceRepository;
import com.tombtale.serviceinventory.repository.ItemTemplateRepository;
import com.tombtale.serviceinventory.support.ItemTemplates;
import com.tombtale.serviceinventory.support.FixedAuthorTestBase;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@Import({ JpaConfig.class, ItemGrantService.class })
@SuppressWarnings("PMD.TooManyMethods") // the test-data builders push the count past PMD's 10
class ItemGrantServiceTest extends FixedAuthorTestBase {

    private static final String POTION = "POTION_HEALTH";
    private static final String SWORD = "SWORD_IRON";
    private static final String BEGINNER_SET = "BEGINNER_SET";
    private static final int POTION_STACK = 10;
    private static final int STACK_WITH_ROOM = 8;
    private static final int QUANTITY = 5;
    private static final int SWORD_COPIES = 3;
    /** The free cells around full stacks in cells 0 and 2. */
    private static final List<Integer> CELLS_AROUND_THE_GAP = List.of(1, 3, 4);

    private final UUID player = UUID.randomUUID();

    @Autowired
    private ItemGrantService itemGrantService;

    @Autowired
    private CharacterInventoryRepository characterInventoryRepository;

    @Autowired
    private ItemTemplateRepository itemTemplateRepository;

    @Autowired
    private ItemInstanceRepository itemInstanceRepository;

    @Autowired
    private ItemGrantRepository itemGrantRepository;

    @Autowired
    private CoinHistoryRepository coinHistoryRepository;

    @Autowired
    private GameRules rules;

    @Autowired
    private TestEntityManager entityManager;

    private CharacterInventory character;
    private int nextCell;

    @BeforeEach
    void aCharacterOfThePlayer() {
        character = aCharacterOf(player);
    }

    @Test
    void fillsTheStackWithRoomThenOpensANewOne() {
        ItemTemplate potion = aTemplate(POTION, POTION_STACK);
        aStack(character, potion, STACK_WITH_ROOM);

        ItemGrant itemGrant = itemGrantService.findOrCreateItemGrant(aPurchase(POTION, QUANTITY));

        assertThat(itemGrant.getOutcome()).isEqualTo(ItemGrantOutcome.GRANTED);
        assertThat(itemGrant.getCharacterId()).isEqualTo(character.getPublicId());
        assertThat(stackSizes(character)).containsExactly(POTION_STACK, STACK_WITH_ROOM + QUANTITY - POTION_STACK);
    }

    @Test
    void fillsNoStackOfAnotherRarityOrWithABonus() {
        ItemTemplate potion = aTemplate(POTION, POTION_STACK);
        aStack(character, potion, Rarity.GREEN, List.of(), STACK_WITH_ROOM);
        aStack(character, potion, Rarity.GRAY, List.of(new BonusLine(Stat.MAX_HP, BigDecimal.ONE)), 1);

        itemGrantService.findOrCreateItemGrant(aPurchase(POTION, QUANTITY));

        assertThat(stackSizes(character)).containsExactly(STACK_WITH_ROOM, 1, QUANTITY);
        assertThat(itemInstanceRepository.findAll(Sort.by("id")).getLast())
                .satisfies(stack -> assertThat(stack.getRarity()).isEqualTo(Rarity.GRAY))
                .satisfies(stack -> assertThat(stack.getBonus()).isEmpty());
    }

    @Test
    void leavesAnotherPlayersStackWithRoomAlone() {
        ItemTemplate potion = aTemplate(POTION, POTION_STACK);
        CharacterInventory someoneElses = aCharacterOf(UUID.randomUUID());
        aStack(someoneElses, potion, STACK_WITH_ROOM);

        itemGrantService.findOrCreateItemGrant(aPurchase(POTION, QUANTITY));

        assertThat(stackSizes(someoneElses)).containsExactly(STACK_WITH_ROOM);
        assertThat(stackSizes(character)).containsExactly(QUANTITY);
    }

    @Test
    void givesEachCopyOfAnItemThatDoesNotStackItsOwnRow() {
        aTemplate(SWORD, 1);

        itemGrantService.findOrCreateItemGrant(aPurchase(SWORD, SWORD_COPIES));

        assertThat(stackSizes(character)).containsExactly(1, 1, 1);
    }

    @Test
    void opensNewStacksInTheLowestFreeCells() {
        ItemTemplate potion = aTemplate(POTION, POTION_STACK);
        aTemplate(SWORD, 1);
        aStack(character, potion, POTION_STACK);
        aStack(character, potion, POTION_STACK).setBagPosition(2);

        itemGrantService.findOrCreateItemGrant(aPurchase(SWORD, SWORD_COPIES));

        assertThat(stacks(character).stream()
                .filter(stack -> SWORD.equals(stack.getTemplate().getCode()))
                .map(ItemInstance::getBagPosition))
                .containsExactlyElementsOf(CELLS_AROUND_THE_GAP);
    }

    @Test
    void givesARedeliveredPurchaseItsFirstItemGrant() {
        aTemplate(POTION, POTION_STACK);
        PurchaseCreatedPayload purchase = aPurchase(POTION, QUANTITY);

        ItemGrant first = itemGrantService.findOrCreateItemGrant(purchase);
        ItemGrant second = itemGrantService.findOrCreateItemGrant(purchase);

        assertThat(second.getPublicId()).isEqualTo(first.getPublicId());
        assertThat(stackSizes(character)).containsExactly(QUANTITY);
        assertThat(itemGrantRepository.findByPurchaseId(purchase.purchasePublicId())).isPresent();
    }

    /** A new player's beginner set can arrive before its character, so the purchase is retried, not rejected. */
    @Test
    void waitsForAPlayerWithNoCharacter() {
        aTemplate(POTION, POTION_STACK);
        PurchaseCreatedPayload purchase = new PurchaseCreatedPayload(UUID.randomUUID(), UUID.randomUUID(), POTION, QUANTITY);

        assertThatThrownBy(() -> itemGrantService.findOrCreateItemGrant(purchase))
                .isInstanceOf(IllegalStateException.class);
        assertThat(itemGrantRepository.findByPurchaseId(purchase.purchasePublicId())).isEmpty();
    }

    /** A gift code pays its coins per copy, writes their history under the purchase, and adds no item. */
    @Test
    void paysAGiftCodesCoins() {
        long gift = rules.coinGifts().get(BEGINNER_SET);
        PurchaseCreatedPayload purchase = aPurchase(BEGINNER_SET, 2);

        ItemGrant itemGrant = itemGrantService.findOrCreateItemGrant(purchase);

        assertThat(itemGrant.getOutcome()).isEqualTo(ItemGrantOutcome.GRANTED);
        assertThat(itemGrant.getCharacterId()).isEqualTo(character.getPublicId());
        assertThat(stackSizes(character)).isEmpty();
        assertThat(characterInventoryRepository.findByPublicId(character.getPublicId()).orElseThrow().getCoins())
                .isEqualTo(2 * gift);
        assertThat(coinHistoryRepository.findAll()).singleElement().satisfies(row -> {
            assertThat(row.getAmount()).isEqualTo(2 * gift);
            assertThat(row.getReason()).isEqualTo(CoinReason.GIFT);
            assertThat(row.getReference()).isEqualTo(purchase.purchasePublicId());
        });
    }

    /** Only the claim box can tell which of them the player wants. */
    @Test
    void rejectsAPlayerWithTwoCharacters() {
        aTemplate(POTION, POTION_STACK);
        CharacterInventory second = aCharacterOf(player);

        ItemGrant itemGrant = itemGrantService.findOrCreateItemGrant(aPurchase(POTION, QUANTITY));

        assertThat(itemGrant.getOutcome()).isEqualTo(ItemGrantOutcome.REJECTED);
        assertThat(itemGrant.getReason()).isEqualTo("NO_SINGLE_CHARACTER");
        assertThat(stackSizes(character)).isEmpty();
        assertThat(stackSizes(second)).isEmpty();
    }

    /** A retired template keeps the copies players own, and grants no more. */
    @Test
    void rejectsARetiredTemplateAndKeepsTheCopiesAlreadyOwned() {
        ItemTemplate sword = aTemplate(SWORD, 1);
        aStack(character, sword, 1);
        sword.setRetired(true);

        ItemGrant itemGrant = itemGrantService.findOrCreateItemGrant(aPurchase(SWORD, 1));

        assertThat(itemGrant.getOutcome()).isEqualTo(ItemGrantOutcome.REJECTED);
        assertThat(itemGrant.getReason()).isEqualTo("RETIRED_ITEM_CODE");
        assertThat(stackSizes(character)).containsExactly(1);
    }

    /** A purchase grants a gray copy, and jewelry is never gray. */
    @Test
    void rejectsAnAmuletAndARing() {
        for (ItemType type : List.of(ItemType.AMULET, ItemType.RING)) {
            itemTemplateRepository.save(ItemTemplates.aTemplate(type.name()).itemType(type).build());

            ItemGrant itemGrant = itemGrantService.findOrCreateItemGrant(aPurchase(type.name(), 1));

            assertThat(itemGrant.getOutcome()).isEqualTo(ItemGrantOutcome.REJECTED);
            assertThat(itemGrant.getReason()).isEqualTo("GRAY_JEWELRY");
        }
        assertThat(stackSizes(character)).isEmpty();
    }

    private CharacterInventory aCharacterOf(UUID owner) {
        return characterInventoryRepository.save(CharacterInventory.builder().playerId(owner).coins(0L).build());
    }

    private ItemTemplate aTemplate(String code, int maxStackSize) {
        return itemTemplateRepository.save(ItemTemplates.aTemplate(code)
                .itemType(ItemType.HELMET).maxStackSize(maxStackSize).build());
    }

    private ItemInstance aStack(CharacterInventory owner, ItemTemplate template, int quantity) {
        return aStack(owner, template, Rarity.GRAY, List.of(), quantity);
    }

    private ItemInstance aStack(
            CharacterInventory owner, ItemTemplate template, Rarity rarity, List<BonusLine> bonus, int quantity) {
        int cell = nextCell;
        nextCell++;
        return itemInstanceRepository.save(ItemInstance.builder()
                .characterInventory(owner).template(template).rarity(rarity).bonus(bonus).quantity(quantity)
                .bagPosition(cell)
                .build());
    }

    private PurchaseCreatedPayload aPurchase(String itemCode, int quantity) {
        return new PurchaseCreatedPayload(UUID.randomUUID(), player, itemCode, quantity);
    }

    private List<Integer> stackSizes(CharacterInventory owner) {
        return stacks(owner).stream().map(ItemInstance::getQuantity).toList();
    }

    /** The character's stacks as the database holds them, oldest first. */
    private List<ItemInstance> stacks(CharacterInventory owner) {
        entityManager.flush();
        entityManager.clear();
        return itemInstanceRepository.findAll(Sort.by("id")).stream()
                .filter(stack -> owner.getId().equals(stack.getCharacterInventory().getId()))
                .toList();
    }
}
