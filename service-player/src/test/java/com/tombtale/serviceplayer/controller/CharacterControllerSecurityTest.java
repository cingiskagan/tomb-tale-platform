package com.tombtale.serviceplayer.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import com.tombtale.serviceplayer.config.SecurityConfig;
import com.tombtale.serviceplayer.domain.ProgressKind;
import com.tombtale.serviceplayer.dto.CharacterDetailResponse;
import com.tombtale.serviceplayer.dto.Loadout;
import com.tombtale.serviceplayer.dto.ProgressEntry;
import com.tombtale.serviceplayer.dto.ProgressReportRequest;
import com.tombtale.serviceplayer.dto.UpdateCharacterStatsRequest;
import com.tombtale.commons.security.PublicIdClaim;
import com.tombtale.commons.security.RoleClaimConverter;
import com.tombtale.serviceplayer.service.CharacterService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@WebMvcTest(CharacterController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("test")
@SuppressWarnings({
        "PMD.TooManyStaticImports",
        "PMD.TooManyMethods",
        "PMD.UnitTestShouldIncludeAssert" })
class CharacterControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CharacterService characterService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private static final String ROLE_PLAYER = "player";
    private static final String ROLE_GAME_MASTER = "game_master";
    private static final String ROLE_PLATFORM_ADMIN = "platform_admin";
    private static final String ROLE_GAME_SERVER = "game_server";
    private static final String SUBJECT = "6f1c2b9e-4d3a-4e8b-9a71-2c5d8e0f3b64";

    private static final UUID PLAYER_PUBLIC_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID CHARACTER_PUBLIC_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final String PLAYER_URL = "/api/v1/players/" + PLAYER_PUBLIC_ID;
    private static final String CHARACTER_URL = PLAYER_URL + "/characters/" + CHARACTER_PUBLIC_ID;
    private static final String STATS_URL = CHARACTER_URL + "/stats";

    private static final String PROGRESS_URL = CHARACTER_URL + "/progress";

    private static final String LOADOUT_URL = CHARACTER_URL + "/loadout";

    private static final String LIST_URL = PLAYER_URL + "/characters";

    private static final int STATS_LEVEL = 2;
    private static final long STATS_XP = 100L;
    private static final int LONGEST_CODE = 64;
    private static final String STAFF = "STAFF";
    private static final long LAST_REPORT = 41L;
    private static final long NEXT_REPORT = 42L;

    private static final String VALID_STATS_BODY = """
            { "progress": [ { "kind": "WEAPON_TYPE", "code": "STAFF", "experiencePoints": 100, "level": 2 } ] }
            """;

    private static final String VALID_REPORT_BODY = """
            { "reportNumber": 42,
              "progress": [ { "kind": "WEAPON_TYPE", "code": "STAFF", "experiencePoints": 100, "level": 2 } ] }
            """;

    private static final String VALID_LOADOUT_BODY = """
            { "firstPassive": "IRON_BODY", "secondPassive": "THORNS", "freeSlot": "STAFF" }
            """;

    private static CharacterDetailResponse aCharacterResponse() {
        return new CharacterDetailResponse(
                CHARACTER_PUBLIC_ID,
                "Aiden the Brave",
                STATS_LEVEL,
                List.of(new ProgressEntry(ProgressKind.WEAPON_TYPE, STAFF, STATS_XP, STATS_LEVEL)),
                LAST_REPORT,
                new Loadout("IRON_BODY", null, STAFF),
                Instant.now());
    }

    /** The game server's token: a service account, so {@code roles} and no {@code public_id}. */
    private static JwtRequestPostProcessor gameServerToken() {
        return jwt()
                .jwt(token -> token.subject(SUBJECT)
                        .claim(RoleClaimConverter.ROLES_CLAIM, List.of(ROLE_GAME_SERVER)))
                .authorities(new RoleClaimConverter());
    }

    private static JwtRequestPostProcessor tokenWithRoles(String... roles) {
        return jwt()
                .jwt(token -> token.subject(SUBJECT)
                        .claim(PublicIdClaim.CLAIM, SUBJECT)
                        .claim(RoleClaimConverter.ROLES_CLAIM, List.of(roles)))
                .authorities(new RoleClaimConverter());
    }

    @Test
    void updateStatsAsAnonymousReturns401() throws Exception {
        mockMvc.perform(patch(STATS_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_STATS_BODY))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(characterService);
    }

    @Test
    void updateStatsAsPlayerReturns403() throws Exception {
        mockMvc.perform(patch(STATS_URL)
                .with(tokenWithRoles(ROLE_PLAYER))
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_STATS_BODY))
                .andExpect(status().isForbidden());

        verifyNoInteractions(characterService);
    }

    /** The game server reports progress elsewhere; the admin's edit is not its to call. */
    @Test
    void updateStatsAsGameServerReturns403() throws Exception {
        mockMvc.perform(patch(STATS_URL)
                .with(gameServerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_STATS_BODY))
                .andExpect(status().isForbidden());

        verifyNoInteractions(characterService);
    }

    @Test
    void updateStatsAsGameMasterReturns200() throws Exception {
        when(characterService.updateCharacterStats(eq(PLAYER_PUBLIC_ID), eq(CHARACTER_PUBLIC_ID), any()))
                .thenReturn(aCharacterResponse());

        mockMvc.perform(patch(STATS_URL)
                .with(tokenWithRoles(ROLE_GAME_MASTER))
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_STATS_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.characterLevel").value(STATS_LEVEL));

        verify(characterService).updateCharacterStats(eq(PLAYER_PUBLIC_ID), eq(CHARACTER_PUBLIC_ID), any());
    }

    /** An admin's rows reach the service as sent, and the answer is the character with its rows. */
    @Test
    void updateStatsAsAdminReturnsTheCharacterWithItsRows() throws Exception {
        when(characterService.updateCharacterStats(eq(PLAYER_PUBLIC_ID), eq(CHARACTER_PUBLIC_ID), any()))
                .thenReturn(aCharacterResponse());

        mockMvc.perform(patch(STATS_URL)
                .with(tokenWithRoles(ROLE_PLATFORM_ADMIN))
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_STATS_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publicId").value(CHARACTER_PUBLIC_ID.toString()))
                .andExpect(jsonPath("$.characterLevel").value(STATS_LEVEL))
                .andExpect(jsonPath("$.progress[0].kind").value("WEAPON_TYPE"))
                .andExpect(jsonPath("$.progress[0].code").value(STAFF))
                .andExpect(jsonPath("$.progress[0].experiencePoints").value(STATS_XP))
                .andExpect(jsonPath("$.progress[0].level").value(STATS_LEVEL));

        ArgumentCaptor<UpdateCharacterStatsRequest> captor = ArgumentCaptor.forClass(UpdateCharacterStatsRequest.class);
        verify(characterService).updateCharacterStats(eq(PLAYER_PUBLIC_ID), eq(CHARACTER_PUBLIC_ID), captor.capture());
        assertThat(captor.getValue().progress()).containsExactly(
                new ProgressEntry(ProgressKind.WEAPON_TYPE, STAFF, STATS_XP, STATS_LEVEL));
    }

    /** A body that breaks a rule is a 400 before the service: no rows, a bad kind or code, level below 1, XP below 0. */
    @ParameterizedTest
    @ValueSource(strings = {
        "{ \"progress\": [] }",
        "{}",
        "{ \"progress\": [ null ] }",
        "{ \"progress\": [ { \"kind\": \"WEAPON\", \"code\": \"STAFF\", \"experiencePoints\": 0, \"level\": 1 } ] }",
        "{ \"progress\": [ { \"code\": \"STAFF\", \"experiencePoints\": 0, \"level\": 1 } ] }",
        "{ \"progress\": [ { \"kind\": \"SKILL\", \"code\": \"heal\", \"experiencePoints\": 0, \"level\": 1 } ] }",
        "{ \"progress\": [ { \"kind\": \"SKILL\", \"code\": \"1HEAL\", \"experiencePoints\": 0, \"level\": 1 } ] }",
        "{ \"progress\": [ { \"kind\": \"SKILL\", \"code\": \"HE-AL\", \"experiencePoints\": 0, \"level\": 1 } ] }",
        "{ \"progress\": [ { \"kind\": \"SKILL\", \"experiencePoints\": 0, \"level\": 1 } ] }",
        "{ \"progress\": [ { \"kind\": \"SKILL\", \"code\": \"HEAL\", \"experiencePoints\": 0, \"level\": 0 } ] }",
        "{ \"progress\": [ { \"kind\": \"SKILL\", \"code\": \"HEAL\", \"experiencePoints\": -1, \"level\": 1 } ] }",
        "{ \"progress\": [ { \"kind\": \"SKILL\", \"code\": \"HEAL\", \"level\": 1 } ] }",
        "{ \"progress\": [ { \"kind\": \"SKILL\", \"code\": \"HEAL\", \"experiencePoints\": 0 } ] }"
    })
    void updateStatsWithABrokenBodyReturns400(String body) throws Exception {
        mockMvc.perform(patch(STATS_URL)
                .with(tokenWithRoles(ROLE_PLATFORM_ADMIN))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(characterService);
    }

    /** A code of 64 characters is the longest the column holds, and it passes. */
    @Test
    void updateStatsAcceptsACodeOfSixtyFourCharacters() throws Exception {
        String code = "A".repeat(LONGEST_CODE);
        when(characterService.updateCharacterStats(eq(PLAYER_PUBLIC_ID), eq(CHARACTER_PUBLIC_ID), any()))
                .thenReturn(aCharacterResponse());

        mockMvc.perform(patch(STATS_URL)
                .with(tokenWithRoles(ROLE_PLATFORM_ADMIN))
                .contentType(MediaType.APPLICATION_JSON)
                .content(oneSkillRow(code)))
                .andExpect(status().isOk());
        mockMvc.perform(patch(STATS_URL)
                .with(tokenWithRoles(ROLE_PLATFORM_ADMIN))
                .contentType(MediaType.APPLICATION_JSON)
                .content(oneSkillRow(code + "A")))
                .andExpect(status().isBadRequest());
    }

    /** A kind and code twice, which the service refuses, reaches the caller as a 400. */
    @Test
    void updateStatsWithARepeatedRowReturns400() throws Exception {
        when(characterService.updateCharacterStats(eq(PLAYER_PUBLIC_ID), eq(CHARACTER_PUBLIC_ID), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "SKILL HEAL is listed twice"));

        mockMvc.perform(patch(STATS_URL)
                .with(tokenWithRoles(ROLE_PLATFORM_ADMIN))
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_STATS_BODY))
                .andExpect(status().isBadRequest());
    }

    /** An unknown character is a 404. */
    @Test
    void updateStatsOfAnUnknownCharacterReturns404() throws Exception {
        when(characterService.updateCharacterStats(eq(PLAYER_PUBLIC_ID), eq(CHARACTER_PUBLIC_ID), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Character not found"));

        mockMvc.perform(patch(STATS_URL)
                .with(tokenWithRoles(ROLE_PLATFORM_ADMIN))
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_STATS_BODY))
                .andExpect(status().isNotFound());
    }

    /** The game server, an admin and a game master read every row and the character level. */
    @Test
    void listCharactersReturnsTheirShapeToTheGameServerAndStaff() throws Exception {
        when(characterService.listCharacters(PLAYER_PUBLIC_ID)).thenReturn(List.of(aCharacterResponse()));

        for (JwtRequestPostProcessor token : List.of(gameServerToken(),
                tokenWithRoles(ROLE_PLATFORM_ADMIN), tokenWithRoles(ROLE_GAME_MASTER))) {
            mockMvc.perform(get(LIST_URL).with(token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].publicId").value(CHARACTER_PUBLIC_ID.toString()))
                    .andExpect(jsonPath("$[0].name").value("Aiden the Brave"))
                    .andExpect(jsonPath("$[0].characterLevel").value(STATS_LEVEL))
                    .andExpect(jsonPath("$[0].progress.length()").value(1))
                    .andExpect(jsonPath("$[0].progress[0].kind").value("WEAPON_TYPE"))
                    .andExpect(jsonPath("$[0].progress[0].code").value(STAFF))
                    .andExpect(jsonPath("$[0].progress[0].experiencePoints").value(STATS_XP))
                    .andExpect(jsonPath("$[0].progress[0].level").value(STATS_LEVEL))
                    .andExpect(jsonPath("$[0].lastReportNumber").value(LAST_REPORT))
                    .andExpect(jsonPath("$[0].loadout.firstPassive").value("IRON_BODY"))
                    .andExpect(jsonPath("$[0].loadout.secondPassive").value(nullValue()))
                    .andExpect(jsonPath("$[0].loadout.freeSlot").value(STAFF))
                    .andExpect(jsonPath("$[0].createdAt").exists())
                    .andExpect(jsonPath("$[0].level").doesNotExist());
        }
    }

    /** Without a token the read is refused before the service. */
    @Test
    void listCharactersAsAnonymousReturns401() throws Exception {
        mockMvc.perform(get(LIST_URL)).andExpect(status().isUnauthorized());

        verifyNoInteractions(characterService);
    }

    /** A player cannot read it, even their own characters. */
    @Test
    void listCharactersAsAPlayerReturns403() throws Exception {
        mockMvc.perform(get(LIST_URL).with(tokenWithRoles(ROLE_PLAYER))).andExpect(status().isForbidden());

        verifyNoInteractions(characterService);
    }

    /** An unknown player is a 404, not an empty list. */
    @Test
    void listCharactersOfAnUnknownPlayerReturns404() throws Exception {
        when(characterService.listCharacters(PLAYER_PUBLIC_ID))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Player not found"));

        mockMvc.perform(get(LIST_URL).with(gameServerToken())).andExpect(status().isNotFound());
    }

    /** Without a token a report is refused before the service. */
    @Test
    void reportProgressAsAnonymousReturns401() throws Exception {
        mockMvc.perform(put(PROGRESS_URL).contentType(MediaType.APPLICATION_JSON).content(VALID_REPORT_BODY))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(characterService);
    }

    /** Only the game server reports: a player, an admin and a game master are refused. */
    @ParameterizedTest
    @ValueSource(strings = {ROLE_PLAYER, ROLE_PLATFORM_ADMIN, ROLE_GAME_MASTER})
    void reportProgressAsAnyoneButTheGameServerReturns403(String role) throws Exception {
        mockMvc.perform(put(PROGRESS_URL)
                .with(tokenWithRoles(role))
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_REPORT_BODY))
                .andExpect(status().isForbidden());

        verifyNoInteractions(characterService);
    }

    /** The game server's report reaches the service as sent, and the answer is a bodiless 204. */
    @Test
    void reportProgressAsTheGameServerReturns204() throws Exception {
        mockMvc.perform(put(PROGRESS_URL)
                .with(gameServerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_REPORT_BODY))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(characterService).applyProgressReport(PLAYER_PUBLIC_ID, CHARACTER_PUBLIC_ID, new ProgressReportRequest(
                NEXT_REPORT, List.of(new ProgressEntry(ProgressKind.WEAPON_TYPE, STAFF, STATS_XP, STATS_LEVEL))));
    }

    /** A new character with no XP yet still reports its number, with an empty list. */
    @Test
    void reportProgressWithNoRowsReturns204() throws Exception {
        mockMvc.perform(put(PROGRESS_URL)
                .with(gameServerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"reportNumber\": 1, \"progress\": [] }"))
                .andExpect(status().isNoContent());

        verify(characterService).applyProgressReport(PLAYER_PUBLIC_ID, CHARACTER_PUBLIC_ID,
                new ProgressReportRequest(1L, List.of()));
    }

    /** A report that breaks a rule is a 400 before the service: a number below 1 or missing, no list, a bad row. */
    @ParameterizedTest
    @ValueSource(strings = {
        "{ \"reportNumber\": 0, \"progress\": [] }",
        "{ \"reportNumber\": -1, \"progress\": [] }",
        "{ \"progress\": [] }",
        "{ \"reportNumber\": 1 }",
        "{ \"reportNumber\": 1, \"progress\": [ null ] }",
        "{ \"reportNumber\": 1, \"progress\": [ { \"kind\": \"SKILL\", \"code\": \"heal\", \"experiencePoints\": 0, \"level\": 1 } ] }",
        "{ \"reportNumber\": 1, \"progress\": [ { \"kind\": \"SKILL\", \"code\": \"HEAL\", \"experiencePoints\": -1, \"level\": 1 } ] }",
        "{ \"reportNumber\": 1, \"progress\": [ { \"kind\": \"SKILL\", \"code\": \"HEAL\", \"experiencePoints\": 0, \"level\": 0 } ] }"
    })
    void reportProgressWithABrokenBodyReturns400(String body) throws Exception {
        mockMvc.perform(put(PROGRESS_URL)
                .with(gameServerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(characterService);
    }

    /** A kind and code twice, which the service refuses, reaches the game server as a 400. */
    @Test
    void reportProgressWithARepeatedRowReturns400() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "SKILL HEAL is listed twice"))
                .when(characterService).applyProgressReport(eq(PLAYER_PUBLIC_ID), eq(CHARACTER_PUBLIC_ID), any());

        mockMvc.perform(put(PROGRESS_URL)
                .with(gameServerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_REPORT_BODY))
                .andExpect(status().isBadRequest());
    }

    /** A report for an unknown character, or another player's, is a 404. */
    @Test
    void reportProgressForAnUnknownCharacterReturns404() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Character not found"))
                .when(characterService).applyProgressReport(eq(PLAYER_PUBLIC_ID), eq(CHARACTER_PUBLIC_ID), any());

        mockMvc.perform(put(PROGRESS_URL)
                .with(gameServerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_REPORT_BODY))
                .andExpect(status().isNotFound());
    }

    /** Without a token a loadout save is refused before the service. */
    @Test
    void saveLoadoutAsAnonymousReturns401() throws Exception {
        mockMvc.perform(put(LOADOUT_URL).contentType(MediaType.APPLICATION_JSON).content(VALID_LOADOUT_BODY))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(characterService);
    }

    /** Only the game server saves a loadout: a player, an admin and a game master are refused. */
    @ParameterizedTest
    @ValueSource(strings = {ROLE_PLAYER, ROLE_PLATFORM_ADMIN, ROLE_GAME_MASTER})
    void saveLoadoutAsAnyoneButTheGameServerReturns403(String role) throws Exception {
        mockMvc.perform(put(LOADOUT_URL)
                .with(tokenWithRoles(role))
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_LOADOUT_BODY))
                .andExpect(status().isForbidden());

        verifyNoInteractions(characterService);
    }

    /** The game server's loadout reaches the service as sent, a missing or null slot being empty, and the answer is 204. */
    @Test
    void saveLoadoutAsTheGameServerReturns204() throws Exception {
        mockMvc.perform(put(LOADOUT_URL)
                .with(gameServerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_LOADOUT_BODY))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        mockMvc.perform(put(LOADOUT_URL)
                .with(gameServerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"secondPassive\": null }"))
                .andExpect(status().isNoContent());

        verify(characterService).saveLoadout(PLAYER_PUBLIC_ID, CHARACTER_PUBLIC_ID,
                new Loadout("IRON_BODY", "THORNS", STAFF));
        verify(characterService).saveLoadout(PLAYER_PUBLIC_ID, CHARACTER_PUBLIC_ID, new Loadout(null, null, null));
    }

    /** A code that is not upper case, is empty or is over 64 characters is a 400 before the service. */
    @ParameterizedTest
    @ValueSource(strings = {
        "{ \"firstPassive\": \"iron_body\" }",
        "{ \"secondPassive\": \"\" }",
        "{ \"freeSlot\": \"1ST\" }",
        "{ \"freeSlot\": \"AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA\" }"
    })
    void saveLoadoutWithABadCodeReturns400(String body) throws Exception {
        mockMvc.perform(put(LOADOUT_URL)
                .with(gameServerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(characterService);
    }

    /** Two equal passives, which the service refuses, reach the game server as a 400. */
    @Test
    void saveLoadoutWithEqualPassivesReturns400() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Both passives are THORNS"))
                .when(characterService).saveLoadout(eq(PLAYER_PUBLIC_ID), eq(CHARACTER_PUBLIC_ID), any());

        mockMvc.perform(put(LOADOUT_URL)
                .with(gameServerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"firstPassive\": \"THORNS\", \"secondPassive\": \"THORNS\" }"))
                .andExpect(status().isBadRequest());
    }

    /** A loadout for an unknown character, or another player's, is a 404. */
    @Test
    void saveLoadoutForAnUnknownCharacterReturns404() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Character not found"))
                .when(characterService).saveLoadout(eq(PLAYER_PUBLIC_ID), eq(CHARACTER_PUBLIC_ID), any());

        mockMvc.perform(put(LOADOUT_URL)
                .with(gameServerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_LOADOUT_BODY))
                .andExpect(status().isNotFound());
    }

    private static String oneSkillRow(String code) {
        return "{ \"progress\": [ { \"kind\": \"SKILL\", \"code\": \"" + code
                + "\", \"experiencePoints\": 0, \"level\": 1 } ] }";
    }
}
