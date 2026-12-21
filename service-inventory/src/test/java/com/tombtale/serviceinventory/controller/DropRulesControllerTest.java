package com.tombtale.serviceinventory.controller;

import com.tombtale.commons.security.RoleClaimConverter;
import com.tombtale.commons.security.RoleConstants;
import com.tombtale.serviceinventory.domain.ItemType;
import com.tombtale.serviceinventory.repository.ItemTemplateRepository;
import com.tombtale.serviceinventory.support.FixedAuthorTestBase;
import com.tombtale.serviceinventory.support.ItemTemplates;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The drop rates as the game server reads them.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
// MockMvc's andExpect is the assertion, which PMD does not see.
@SuppressWarnings("PMD.UnitTestShouldIncludeAssert")
class DropRulesControllerTest extends FixedAuthorTestBase {

    private static final String RULES_URL = "/api/v1/inventory/drop-rules";
    private static final int ITEM_CHANCE = 20;
    private static final int GRAY_PERCENT = 60;
    private static final double RED_PERCENT = 0.1;
    private static final int COINS_MAX = 4;
    private static final int CAP_LEVEL = 7;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ItemTemplateRepository itemTemplateRepository;

    @AfterEach
    void removeCommittedRows() {
        itemTemplateRepository.deleteAllInBatch();
    }

    /** The answer has the file's rates and every active template by code, with jewelry starting at green. */
    @Test
    void theGameServerReadsTheRatesAndTheItems() throws Exception {
        itemTemplateRepository.save(ItemTemplates.aTemplate("RING_HORN").build());
        itemTemplateRepository.save(ItemTemplates.aTemplate("CAP_LEATHER").name("Fur-Trimmed Cap")
                .itemType(ItemType.HELMET).minLevel(CAP_LEVEL).build());
        itemTemplateRepository.save(ItemTemplates.aTemplate("AMULET_OLD").retired(true).build());

        readAs(RoleConstants.GAME_SERVER)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itemChancePercent").value(ITEM_CHANCE))
                .andExpect(jsonPath("$.rarityPercent.GRAY").value(GRAY_PERCENT))
                .andExpect(jsonPath("$.rarityPercent.RED").value(RED_PERCENT))
                .andExpect(jsonPath("$.coinsPerLevel.max").value(COINS_MAX))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].code").value("CAP_LEATHER"))
                .andExpect(jsonPath("$.items[0].name").value("Fur-Trimmed Cap"))
                .andExpect(jsonPath("$.items[0].itemType").value("HELMET"))
                .andExpect(jsonPath("$.items[0].minLevel").value(CAP_LEVEL))
                .andExpect(jsonPath("$.items[0].lowestRarity").value("GRAY"))
                .andExpect(jsonPath("$.items[1].lowestRarity").value("GREEN"));
    }

    /** Players don't learn the rates here, and a call without a token answers 401. */
    @Test
    void anyoneElseIsRefused() throws Exception {
        readAs(RoleConstants.PLAYER).andExpect(status().isForbidden());
        mockMvc.perform(get(RULES_URL)).andExpect(status().isUnauthorized());
    }

    private ResultActions readAs(String role) throws Exception {
        return mockMvc.perform(get(RULES_URL).with(jwt()
                .jwt(token -> token.claim(RoleClaimConverter.ROLES_CLAIM, List.of(role)))
                .authorities(new RoleClaimConverter())));
    }
}
