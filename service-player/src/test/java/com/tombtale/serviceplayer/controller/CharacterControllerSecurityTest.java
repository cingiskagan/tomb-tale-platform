package com.tombtale.serviceplayer.controller;

import org.junit.jupiter.api.Test;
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
import com.tombtale.serviceplayer.dto.CharacterResponse;
import com.tombtale.serviceplayer.dto.UpdateCharacterStatsRequest;
import com.tombtale.commons.security.PublicIdClaim;
import com.tombtale.commons.security.RoleClaimConverter;
import com.tombtale.serviceplayer.service.CharacterService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
    private static final String STATS_URL = "/api/v1/players/" + PLAYER_PUBLIC_ID
            + "/characters/" + CHARACTER_PUBLIC_ID + "/stats";

    private static final String LIST_URL = "/api/v1/players/" + PLAYER_PUBLIC_ID + "/characters";

    private static final int STATS_LEVEL = 2;
    private static final long STATS_XP = 100L;

    private static final String VALID_STATS_BODY = """
            {
              "level": 2,
              "experiencePoints": 100
            }
            """;

    /** level 0 violates @Min(1) on UpdateCharacterStatsRequest → 400. */
    private static final String INVALID_STATS_BODY = """
            {
              "level": 0,
              "experiencePoints": 100
            }
            """;

    private static CharacterResponse aCharacterResponse() {
        return new CharacterResponse(
                CHARACTER_PUBLIC_ID,
                "Aiden the Brave",
                STATS_LEVEL,
                STATS_XP,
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

    @Test
    void updateStatsAsGameMasterReturns200() throws Exception {
        when(characterService.updateCharacterStats(eq(PLAYER_PUBLIC_ID), eq(CHARACTER_PUBLIC_ID), any()))
                .thenReturn(aCharacterResponse());

        mockMvc.perform(patch(STATS_URL)
                .with(tokenWithRoles(ROLE_GAME_MASTER))
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_STATS_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.level").value(STATS_LEVEL));

        verify(characterService).updateCharacterStats(eq(PLAYER_PUBLIC_ID), eq(CHARACTER_PUBLIC_ID), any());
    }

    @Test
    void updateStatsAsAdminReturns200() throws Exception {
        when(characterService.updateCharacterStats(eq(PLAYER_PUBLIC_ID), eq(CHARACTER_PUBLIC_ID), any()))
                .thenReturn(aCharacterResponse());

        mockMvc.perform(patch(STATS_URL)
                .with(tokenWithRoles(ROLE_PLATFORM_ADMIN))
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_STATS_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.level").value(STATS_LEVEL));

        ArgumentCaptor<UpdateCharacterStatsRequest> captor = ArgumentCaptor.forClass(UpdateCharacterStatsRequest.class);
        verify(characterService).updateCharacterStats(eq(PLAYER_PUBLIC_ID), eq(CHARACTER_PUBLIC_ID), captor.capture());
        assertThat(captor.getValue().getExperiencePoints()).isEqualTo(STATS_XP);
        assertThat(captor.getValue().getLevel()).isEqualTo(STATS_LEVEL);
    }

    @Test
    void updateStatsAsAdminWithLevelZeroReturns400() throws Exception {
        mockMvc.perform(patch(STATS_URL)
                .with(tokenWithRoles(ROLE_PLATFORM_ADMIN))
                .contentType(MediaType.APPLICATION_JSON)
                .content(INVALID_STATS_BODY))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(characterService);
    }

    /** The game server reads a player's characters, and each carries its publicId and name. */
    @Test
    void listCharactersAsGameServerReturnsTheirShape() throws Exception {
        when(characterService.listCharacters(PLAYER_PUBLIC_ID)).thenReturn(List.of(aCharacterResponse()));

        mockMvc.perform(get(LIST_URL).with(gameServerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].publicId").value(CHARACTER_PUBLIC_ID.toString()))
                .andExpect(jsonPath("$[0].name").value("Aiden the Brave"))
                .andExpect(jsonPath("$[0].level").value(STATS_LEVEL))
                .andExpect(jsonPath("$[0].experiencePoints").value(STATS_XP));
    }

    /** Without a token the read is refused before the service. */
    @Test
    void listCharactersAsAnonymousReturns401() throws Exception {
        mockMvc.perform(get(LIST_URL)).andExpect(status().isUnauthorized());

        verifyNoInteractions(characterService);
    }

    /** No person's role reads it, not even an admin's: it is the game server's alone. */
    @Test
    void listCharactersAsAPersonReturns403() throws Exception {
        for (String role : List.of(ROLE_PLAYER, ROLE_GAME_MASTER, ROLE_PLATFORM_ADMIN)) {
            mockMvc.perform(get(LIST_URL).with(tokenWithRoles(role))).andExpect(status().isForbidden());
        }

        verifyNoInteractions(characterService);
    }

    /** An unknown player is a 404, not an empty list. */
    @Test
    void listCharactersOfAnUnknownPlayerReturns404() throws Exception {
        when(characterService.listCharacters(PLAYER_PUBLIC_ID))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Player not found"));

        mockMvc.perform(get(LIST_URL).with(gameServerToken())).andExpect(status().isNotFound());
    }
}
