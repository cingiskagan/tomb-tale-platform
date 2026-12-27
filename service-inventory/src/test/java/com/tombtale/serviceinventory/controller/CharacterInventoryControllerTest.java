package com.tombtale.serviceinventory.controller;

import com.tombtale.commons.security.PublicIdClaim;
import com.tombtale.commons.security.RoleClaimConverter;
import com.tombtale.commons.security.RoleConstants;
import com.tombtale.serviceinventory.domain.BonusLine;
import com.tombtale.serviceinventory.domain.EquipmentSlot;
import com.tombtale.serviceinventory.domain.ItemType;
import com.tombtale.serviceinventory.domain.WeaponType;
import com.tombtale.serviceinventory.domain.Rarity;
import com.tombtale.serviceinventory.domain.Stat;
import com.tombtale.serviceinventory.entity.CharacterInventory;
import com.tombtale.serviceinventory.entity.ItemIcon;
import com.tombtale.serviceinventory.entity.ItemInstance;
import com.tombtale.serviceinventory.entity.ItemSet;
import com.tombtale.serviceinventory.entity.ItemTemplate;
import com.tombtale.serviceinventory.repository.CharacterInventoryRepository;
import com.tombtale.serviceinventory.repository.ItemIconRepository;
import com.tombtale.serviceinventory.repository.ItemInstanceRepository;
import com.tombtale.serviceinventory.repository.ItemSetRepository;
import com.tombtale.serviceinventory.repository.ItemTemplateRepository;
import com.tombtale.serviceinventory.support.FixedAuthorTestBase;
import com.tombtale.serviceinventory.support.ItemTemplates;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The inventory read from the token to the rows, on a real Postgres.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
// MockMvc's andExpect is the assertion, which PMD does not see, and the fixture needs its helpers.
@SuppressWarnings({"PMD.UnitTestShouldIncludeAssert", "PMD.TooManyMethods", "PMD.TooManyStaticImports"})
class CharacterInventoryControllerTest extends FixedAuthorTestBase {

    private static final String CHARACTERS_URL = "/api/v1/inventory/characters/";
    private static final UUID OWNER = UUID.randomUUID();
    private static final String ICON_HASH = "a".repeat(64);
    private static final long COINS = 1234L;
    private static final int SWORD_DAMAGE = 12;
    /** Quality 1 at item level 1: 30% of 8. */
    private static final int ROLLED_DAMAGE = 2;
    private static final BigDecimal CRIT_QUALITY = new BigDecimal("0.2");
    /** 5 + 0.2 x 15. */
    private static final int ROLLED_CRIT = 8;
    private static final int KNIFE_LEVEL = 6;
    /** Quality 1 at item level 6: 30% of 21. */
    private static final int KNIFE_DAMAGE_LINE = 6;
    /** Damage once and crit damage twice. */
    private static final int SWORD_LINES = 3;
    private static final int SET_ARMOR = 10;
    private static final int SET_HP = 30;
    /** The Ragged set of docs/design/items.md: 2 pieces add 10 HP, 3 add 10 max stamina, 4 add 1 stamina regeneration. */
    private static final int RAGGED_HP = 10;
    private static final int RAGGED_STAMINA = 10;
    private static final int RAGGED_WORN = 3;
    private static final String IRON_SET = "IRON_SET";
    private static final String FIRST_SET = "$.sets[0]";
    /** Damage, crit damage and armor. */
    private static final int EQUIPPED_STATS = 3;
    private static final int RING_CELL = 2;
    private static final String SWORD = "$.equipment.MAIN_HAND";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CharacterInventoryRepository characterInventoryRepository;

    @Autowired
    private ItemInstanceRepository itemInstanceRepository;

    @Autowired
    private ItemTemplateRepository itemTemplateRepository;

    @Autowired
    private ItemSetRepository itemSetRepository;

    @Autowired
    private ItemIconRepository itemIconRepository;

    private CharacterInventory character;
    private ItemInstance helmet;

    /** A blue sword and a helmet of the iron set equipped, which reach its 2-piece bonus, and a ring in cell 2. */
    @BeforeEach
    void aCharacterWithTheIronSetEquippedAndARingInTheBag() {
        itemIconRepository.save(ItemIcon.builder().hash(ICON_HASH).contentType("image/png").data(new byte[1]).build());
        ItemSet ironSet = itemSetRepository.save(aSet(IRON_SET,
                Map.of(Stat.ARMOR, SET_ARMOR), Map.of(Stat.MAX_HP, SET_HP), Map.of(Stat.MAX_HP, SET_HP)));
        character = characterInventoryRepository.save(CharacterInventory.builder().playerId(OWNER).coins(COINS).build());

        ItemTemplate sword = itemTemplateRepository.save(aTemplate("SWORD_IRON", ItemType.ONE_HANDED_WEAPON, ironSet)
                .baseStats(Map.of(Stat.DAMAGE, SWORD_DAMAGE))
                .iconHash(ICON_HASH)
                .build());
        itemInstanceRepository.save(anItem(sword)
                .rarity(Rarity.BLUE)
                .bonus(List.of(new BonusLine(Stat.DAMAGE, BigDecimal.ONE),
                        new BonusLine(Stat.CRIT_DAMAGE, CRIT_QUALITY), new BonusLine(Stat.CRIT_DAMAGE, CRIT_QUALITY)))
                .equipmentSlot(EquipmentSlot.MAIN_HAND)
                .build());
        helmet = itemInstanceRepository.save(
                anItem(itemTemplateRepository.save(aTemplate("HELMET_IRON", ItemType.HELMET, ironSet).build()))
                        .equipmentSlot(EquipmentSlot.HEAD)
                        .build());
        itemInstanceRepository.save(
                anItem(itemTemplateRepository.save(aTemplate("RING_GOLD", ItemType.RING, null).build()))
                        .bagPosition(RING_CELL)
                        .build());
    }

    @AfterEach
    void removeCommittedRows() {
        itemInstanceRepository.deleteAllInBatch();
        characterInventoryRepository.deleteAllInBatch();
        itemTemplateRepository.deleteAllInBatch();
        itemSetRepository.deleteAllInBatch();
        itemIconRepository.deleteAllInBatch();
    }

    @Test
    void anAdminReadsTheEquipmentBySlotAndTheBagByCell() throws Exception {
        read(character.getPublicId(), tokenOf(UUID.randomUUID(), RoleConstants.PLATFORM_ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.characterId").value(character.getPublicId().toString()))
                .andExpect(jsonPath("$.coins").value(COINS))
                .andExpect(jsonPath(SWORD + ".code").value("SWORD_IRON"))
                .andExpect(jsonPath(SWORD + ".rarity").value("BLUE"))
                .andExpect(jsonPath(SWORD + ".iconUrl").value("/api/v1/inventory/icons/" + ICON_HASH))
                .andExpect(jsonPath(SWORD + ".bonus.length()").value(SWORD_LINES))
                .andExpect(jsonPath(SWORD + ".bonus[2].stat").value("CRIT_DAMAGE"))
                .andExpect(jsonPath(SWORD + ".bonus[2].quality").value(CRIT_QUALITY.doubleValue()))
                .andExpect(jsonPath(SWORD + ".bonus[2].value").value(ROLLED_CRIT))
                .andExpect(jsonPath(SWORD + ".finalStats.DAMAGE").value(SWORD_DAMAGE + ROLLED_DAMAGE))
                .andExpect(jsonPath(SWORD + ".finalStats.CRIT_DAMAGE").value(2 * ROLLED_CRIT))
                .andExpect(jsonPath("$.equipment.HEAD.code").value("HELMET_IRON"))
                .andExpect(jsonPath("$.equipment.OFF_HAND").doesNotExist())
                .andExpect(jsonPath("$.bag[0].code").value("RING_GOLD"))
                .andExpect(jsonPath("$.bag[0].bagPosition").value(RING_CELL))
                .andExpect(jsonPath(SWORD + ".setCode").value(IRON_SET))
                .andExpect(jsonPath("$.bag[0].setCode").doesNotExist())
                .andExpect(jsonPath(FIRST_SET + ".code").value(IRON_SET))
                .andExpect(jsonPath(FIRST_SET + ".wornPieces").value(2))
                .andExpect(jsonPath(FIRST_SET + ".twoPieceBonus.ARMOR").value(SET_ARMOR))
                .andExpect(jsonPath(FIRST_SET + ".fourPieceBonus.MAX_HP").value(SET_HP));
    }

    /** The equipment's stats add the equipped items and the 2-piece bonus; the ring in the bag adds nothing. */
    @Test
    void theEquipmentStatsAddUpTheItemsAndTheSetBonusesReached() throws Exception {
        read(character.getPublicId(), tokenOf(OWNER, RoleConstants.PLAYER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.equipmentStats.DAMAGE").value(SWORD_DAMAGE + ROLLED_DAMAGE))
                .andExpect(jsonPath("$.equipmentStats.CRIT_DAMAGE").value(2 * ROLLED_CRIT))
                .andExpect(jsonPath("$.equipmentStats.ARMOR").value(SET_ARMOR))
                .andExpect(jsonPath("$.equipmentStats.length()").value(EQUIPPED_STATS));
    }

    /** The stored line keeps only its quality, so a template moved to level 6 turns its 2 damage into 6. */
    @Test
    void anOwnedLineFollowsItsTemplatesLevel() throws Exception {
        ItemTemplate sword = itemTemplateRepository.findByCode("SWORD_IRON").orElseThrow();
        sword.setMinLevel(KNIFE_LEVEL);
        itemTemplateRepository.save(sword);

        read(character.getPublicId(), tokenOf(OWNER, RoleConstants.PLAYER))
                .andExpect(status().isOk())
                .andExpect(jsonPath(SWORD + ".bonus[0].value").value(KNIFE_DAMAGE_LINE))
                .andExpect(jsonPath(SWORD + ".finalStats.DAMAGE").value(SWORD_DAMAGE + KNIFE_DAMAGE_LINE));
    }

    /** A piece in the bag isn't worn, so one worn piece reaches no bonus, but the read still lists the set. */
    @Test
    void aSetWithAPieceInTheBagGivesNoBonus() throws Exception {
        helmet.setEquipmentSlot(null);
        helmet.setBagPosition(0);
        itemInstanceRepository.save(helmet);

        read(character.getPublicId(), tokenOf(OWNER, RoleConstants.PLAYER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bag[0].code").value("HELMET_IRON"))
                .andExpect(jsonPath(FIRST_SET + ".wornPieces").value(1))
                .andExpect(jsonPath("$.equipmentStats.ARMOR").doesNotExist());
    }

    /** The set example in docs/design/items.md: 3 Ragged pieces and a Leather chest reach 2 of Ragged's 3 bonuses. */
    @Test
    void threeRaggedPiecesAndALeatherChestReachTwoRaggedBonuses() throws Exception {
        ItemSet ragged = itemSetRepository.save(aSet("RAGGED_SET", Map.of(Stat.MAX_HP, RAGGED_HP),
                Map.of(Stat.MAX_STAMINA, RAGGED_STAMINA), Map.of(Stat.STAMINA_REGENERATION, 1)));
        ItemSet leather = itemSetRepository.save(aSet("LEATHER_SET", Map.of(Stat.MAX_HP, RAGGED_HP),
                Map.of(Stat.MAX_HP, RAGGED_HP), Map.of(Stat.MAX_HP, RAGGED_HP)));
        character = characterInventoryRepository.save(CharacterInventory.builder().playerId(OWNER).coins(0L).build());
        wear("RAGGED_FEET", ItemType.BOOTS, ragged, EquipmentSlot.FEET);
        wear("RAGGED_HANDS", ItemType.GLOVES, ragged, EquipmentSlot.HANDS);
        wear("RAGGED_HEAD", ItemType.HELMET, ragged, EquipmentSlot.HEAD);
        itemTemplateRepository.save(aTemplate("RAGGED_CHEST", ItemType.ARMOR, ragged).build());
        wear("LEATHER_CHEST", ItemType.ARMOR, leather, EquipmentSlot.CHEST);

        read(character.getPublicId(), tokenOf(OWNER, RoleConstants.PLAYER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.equipmentStats.MAX_HP").value(RAGGED_HP))
                .andExpect(jsonPath("$.equipmentStats.MAX_STAMINA").value(RAGGED_STAMINA))
                .andExpect(jsonPath("$.equipmentStats.length()").value(2))
                .andExpect(jsonPath("$.sets[0].code").value("LEATHER_SET"))
                .andExpect(jsonPath("$.sets[0].wornPieces").value(1))
                .andExpect(jsonPath("$.sets[1].code").value("RAGGED_SET"))
                .andExpect(jsonPath("$.sets[1].wornPieces").value(RAGGED_WORN));
    }

    @Test
    void anotherPlayersCharacterAnswers403() throws Exception {
        read(character.getPublicId(), tokenOf(UUID.randomUUID(), RoleConstants.PLAYER, RoleConstants.GAME_MASTER))
                .andExpect(status().isForbidden());
    }

    /** The game server reads any character, though its token names no player. */
    @Test
    void theGameServerReadsAnyCharacter() throws Exception {
        read(character.getPublicId(), gameServerToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath(SWORD + ".setCode").value(IRON_SET))
                .andExpect(jsonPath(FIRST_SET + ".code").value(IRON_SET));
    }

    /** The game server's read creates nothing: an unknown character is a 404. */
    @Test
    void theGameServerGets404ForAnUnknownCharacter() throws Exception {
        read(UUID.randomUUID(), gameServerToken()).andExpect(status().isNotFound());
    }

    @Test
    void anUnknownCharacterAnswers404() throws Exception {
        read(UUID.randomUUID(), tokenOf(OWNER, RoleConstants.PLAYER))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void aCallWithoutATokenAnswers401() throws Exception {
        mockMvc.perform(get(CHARACTERS_URL + character.getPublicId())).andExpect(status().isUnauthorized());
    }

    private static ItemSet aSet(
            String code, Map<Stat, Integer> twoPieces, Map<Stat, Integer> threePieces, Map<Stat, Integer> fourPieces) {
        return ItemSet.builder().code(code).name(code)
                .twoPieceBonus(twoPieces).threePieceBonus(threePieces).fourPieceBonus(fourPieces).build();
    }

    private void wear(String code, ItemType type, ItemSet set, EquipmentSlot slot) {
        itemInstanceRepository.save(anItem(itemTemplateRepository.save(aTemplate(code, type, set).build()))
                .equipmentSlot(slot)
                .build());
    }

    private static ItemTemplate.ItemTemplateBuilder<?, ?> aTemplate(String code, ItemType type, ItemSet set) {
        return ItemTemplates.aTemplate(code).itemType(type).weaponType(WeaponType.forItemType(type)).itemSet(set);
    }

    private ItemInstance.ItemInstanceBuilder<?, ?> anItem(ItemTemplate template) {
        return ItemInstance.builder().characterInventory(character).template(template).quantity(1);
    }

    private ResultActions read(UUID characterId, JwtRequestPostProcessor token) throws Exception {
        return mockMvc.perform(get(CHARACTERS_URL + characterId).with(token));
    }

    /** A service account's token: {@code game_server} and no {@code public_id}. */
    private static JwtRequestPostProcessor gameServerToken() {
        return jwt()
                .jwt(token -> token.subject(UUID.randomUUID().toString())
                        .claim(RoleClaimConverter.ROLES_CLAIM, List.of(RoleConstants.GAME_SERVER)))
                .authorities(new RoleClaimConverter());
    }

    private static JwtRequestPostProcessor tokenOf(UUID player, String... roles) {
        return jwt()
                .jwt(token -> token.subject(player.toString())
                        .claim(PublicIdClaim.CLAIM, player.toString())
                        .claim(RoleClaimConverter.ROLES_CLAIM, List.of(roles)))
                .authorities(new RoleClaimConverter());
    }
}
