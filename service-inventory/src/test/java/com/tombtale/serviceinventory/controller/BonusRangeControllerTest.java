package com.tombtale.serviceinventory.controller;

import com.tombtale.commons.security.PublicIdClaim;
import com.tombtale.commons.security.RoleClaimConverter;
import com.tombtale.commons.security.RoleConstants;
import com.tombtale.serviceinventory.support.FixedAuthorTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The ranges the portal shows beside a custom bonus.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
// MockMvc's andExpect is the assertion, which PMD does not see.
@SuppressWarnings("PMD.UnitTestShouldIncludeAssert")
class BonusRangeControllerTest extends FixedAuthorTestBase {

    private static final String RANGES_URL = "/api/v1/inventory/bonus-ranges";
    private static final String ITEM_LEVEL = "itemLevel";
    /** 10% and 30% of 21, 30% of 60, and at level 1 30% of 8. */
    private static final double DAMAGE_MIN = 2.1;
    private static final double DAMAGE_MAX = 6.3;
    private static final double HP_MAX = 18.0;
    private static final double LEVEL_1_DAMAGE_MAX = 2.4;
    private static final int CRIT_CHANCE_MAX = 3;
    private static final UUID ADMIN = UUID.fromString("0b9b7c2e-5f4d-4c3a-8e1f-7a6b5c4d3e2f");

    @Autowired
    private MockMvc mockMvc;

    /** At item level 6 the references are 21 damage and 60 HP, and each type answers with its own pool's stats. */
    @Test
    void eachItemTypeAnswersWithItsPoolsRangesAtTheLevel() throws Exception {
        readRanges("6")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ONE_HANDED_WEAPON.DAMAGE.min").value(DAMAGE_MIN))
                .andExpect(jsonPath("$.ONE_HANDED_WEAPON.DAMAGE.max").value(DAMAGE_MAX))
                .andExpect(jsonPath("$.ONE_HANDED_WEAPON.CRIT_CHANCE.max").value(CRIT_CHANCE_MAX))
                .andExpect(jsonPath("$.ONE_HANDED_WEAPON.MAX_HP").doesNotExist())
                .andExpect(jsonPath("$.HELMET.MAX_HP.max").value(HP_MAX))
                .andExpect(jsonPath("$.RING.DAMAGE.max").value(DAMAGE_MAX))
                .andExpect(jsonPath("$.RING.MAX_HP.max").value(HP_MAX));
        readRanges("1")
                .andExpect(jsonPath("$.ONE_HANDED_WEAPON.DAMAGE.max").value(LEVEL_1_DAMAGE_MAX))
                .andExpect(jsonPath("$.ONE_HANDED_WEAPON.CRIT_CHANCE.max").value(CRIT_CHANCE_MAX));
    }

    /** Levels start at 1, and a range means nothing without one. */
    @Test
    void aMissingOrZeroLevelAnswers400() throws Exception {
        mockMvc.perform(get(RANGES_URL).with(tokenWithRoles(RoleConstants.PLATFORM_ADMIN)))
                .andExpect(status().isBadRequest());
        readRanges("0").andExpect(status().isBadRequest());
    }

    /** Only the custom item form needs them, and only an admin opens it. */
    @Test
    void aPlayerIsRefused() throws Exception {
        mockMvc.perform(get(RANGES_URL).param(ITEM_LEVEL, "6").with(tokenWithRoles(RoleConstants.PLAYER)))
                .andExpect(status().isForbidden());
    }

    private ResultActions readRanges(String itemLevel) throws Exception {
        return mockMvc.perform(get(RANGES_URL).param(ITEM_LEVEL, itemLevel)
                .with(tokenWithRoles(RoleConstants.PLATFORM_ADMIN)));
    }

    private static JwtRequestPostProcessor tokenWithRoles(String... roles) {
        return jwt()
                .jwt(token -> token.subject(ADMIN.toString())
                        .claim(PublicIdClaim.CLAIM, ADMIN.toString())
                        .claim(RoleClaimConverter.ROLES_CLAIM, List.of(roles)))
                .authorities(new RoleClaimConverter());
    }
}
