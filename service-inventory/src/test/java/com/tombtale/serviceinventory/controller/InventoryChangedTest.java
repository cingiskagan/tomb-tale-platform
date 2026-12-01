package com.tombtale.serviceinventory.controller;

import com.tombtale.commons.entity.OutboxEvent;
import com.tombtale.commons.outbox.OutboxEventRepository;
import com.tombtale.commons.security.PublicIdClaim;
import com.tombtale.commons.security.RoleClaimConverter;
import com.tombtale.commons.security.RoleConstants;
import com.tombtale.serviceinventory.domain.EquipmentSlot;
import com.tombtale.serviceinventory.domain.ItemType;
import com.tombtale.serviceinventory.domain.Stat;
import com.tombtale.serviceinventory.entity.CharacterInventory;
import com.tombtale.serviceinventory.entity.ItemInstance;
import com.tombtale.serviceinventory.repository.CharacterInventoryRepository;
import com.tombtale.serviceinventory.repository.ItemInstanceRepository;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * An equipment change writes {@code inventory.changed} with the new stats into the outbox (ADR 0039).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@SuppressWarnings("PMD.TooManyStaticImports")
class InventoryChangedTest extends FixedAuthorTestBase {

    private static final String CHANGED = "inventory.changed";
    private static final UUID OWNER = UUID.randomUUID();
    private static final int HELMET_ARMOR = 7;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private CharacterInventoryRepository characterInventoryRepository;

    @Autowired
    private ItemInstanceRepository itemInstanceRepository;

    @Autowired
    private ItemTemplateRepository itemTemplateRepository;

    private CharacterInventory character;
    private ItemInstance helmet;

    /** A character with a helmet of 7 armor in cell 0. */
    @BeforeEach
    void aCharacterWithAHelmetInTheBag() {
        character = characterInventoryRepository.save(CharacterInventory.builder().playerId(OWNER).coins(0L).build());
        helmet = itemInstanceRepository.save(ItemInstance.builder()
                .characterInventory(character)
                .template(itemTemplateRepository.save(ItemTemplates.aTemplate("HELMET_IRON")
                        .itemType(ItemType.HELMET)
                        .baseStats(Map.of(Stat.ARMOR, HELMET_ARMOR))
                        .build()))
                .quantity(1)
                .bagPosition(0)
                .build());
    }

    @AfterEach
    void removeCommittedRows() {
        outboxEventRepository.deleteAllInBatch();
        itemInstanceRepository.deleteAllInBatch();
        characterInventoryRepository.deleteAllInBatch();
        itemTemplateRepository.deleteAllInBatch();
    }

    /** An equip and an unequip each write one event, carrying the owner and the stats after the change. */
    @Test
    void anEquipAndAnUnequipEachTellTheNewStats() throws Exception {
        equipHelmet();
        mockMvc.perform(delete(headUrl()).with(ownersToken())).andExpect(status().isOk());

        List<OutboxEvent> events = changes();
        assertThat(events).hasSize(2);
        JsonNode equipped = data(events.get(0));
        assertThat(equipped.get("characterPublicId").asString()).isEqualTo(character.getPublicId().toString());
        assertThat(equipped.get("playerPublicId").asString()).isEqualTo(OWNER.toString());
        assertThat(equipped.get("equipmentStats").get("ARMOR").asInt()).isEqualTo(HELMET_ARMOR);
        assertThat(data(events.get(1)).get("equipmentStats").isEmpty()).isTrue();
    }

    /** A call that changes no equipment, such as a second equip into the same slot, writes no event. */
    @Test
    void aCallThatChangesNoEquipmentWritesNone() throws Exception {
        equipHelmet();
        equipHelmet();
        mockMvc.perform(delete(characterUrl() + "/equipment/" + EquipmentSlot.CHEST).with(ownersToken()))
                .andExpect(status().isOk());

        assertThat(changes()).hasSize(1);
    }

    private void equipHelmet() throws Exception {
        mockMvc.perform(put(headUrl()).with(ownersToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemId\": \"%s\"}".formatted(helmet.getPublicId())))
                .andExpect(status().isOk());
    }

    private List<OutboxEvent> changes() {
        return outboxEventRepository.findAll().stream()
                .filter(event -> CHANGED.equals(event.getEventType()))
                .filter(event -> character.getPublicId().equals(event.getAggregateId()))
                .sorted((first, second) -> first.getId().compareTo(second.getId()))
                .toList();
    }

    private JsonNode data(OutboxEvent event) {
        return objectMapper.readTree(event.getPayload());
    }

    private String characterUrl() {
        return "/api/v1/inventory/characters/" + character.getPublicId();
    }

    private String headUrl() {
        return characterUrl() + "/equipment/" + EquipmentSlot.HEAD;
    }

    private static JwtRequestPostProcessor ownersToken() {
        return jwt()
                .jwt(token -> token.subject(OWNER.toString())
                        .claim(PublicIdClaim.CLAIM, OWNER.toString())
                        .claim(RoleClaimConverter.ROLES_CLAIM, List.of(RoleConstants.PLAYER)))
                .authorities(new RoleClaimConverter());
    }
}
