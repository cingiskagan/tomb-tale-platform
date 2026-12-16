package com.tombtale.serviceplayer;

import com.jayway.jsonpath.JsonPath;
import com.tombtale.commons.audit.SystemActor;
import com.tombtale.commons.outbox.OutboxEventRepository;
import com.tombtale.commons.security.PublicIdClaim;
import com.tombtale.commons.security.RoleClaimConverter;
import com.tombtale.commons.security.RoleConstants;
import com.tombtale.serviceplayer.entity.GameCharacter;
import com.tombtale.serviceplayer.repository.PlayerRepository;
import com.tombtale.serviceplayer.support.PostgresTestBase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Who a loadout save names as its author, from the game server's token through the real auditor to the row.
 * Not a {@code FixedAuthorTestBase}: its stand-in auditor would hide a token the real one refuses.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@SuppressWarnings("PMD.TooManyStaticImports")
class LoadoutAuthorTest extends PostgresTestBase {

    private static final String LOADOUT_BODY = """
            { "firstPassive": "IRON_BODY", "secondPassive": null, "freeSlot": "HEAL" }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PlayerRepository playerRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    private final UUID playerPublicId = UUID.randomUUID();

    @AfterEach
    void removeCommittedPlayer() {
        playerRepository.findByPublicIdWithCharacters(playerPublicId).ifPresent(player -> {
            outboxEventRepository.deleteAll(outboxEventRepository.findAll().stream()
                    .filter(event -> event.getAggregateId().equals(playerPublicId))
                    .toList());
            playerRepository.delete(player);
        });
    }

    /** A game server token with no public_id saves the loadout, and the character names the game server. */
    @Test
    void aLoadoutFromTheGameServersTokenNamesTheGameServer() throws Exception {
        String profile = mockMvc.perform(post("/api/v1/players/me").with(playerToken()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String characterPublicId = JsonPath.read(profile, "$.characters[0].publicId");

        mockMvc.perform(put("/api/v1/players/" + playerPublicId + "/characters/" + characterPublicId + "/loadout")
                .with(gameServerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(LOADOUT_BODY))
                .andExpect(status().isNoContent());

        GameCharacter character = playerRepository.findByPublicIdWithCharacters(playerPublicId).orElseThrow()
                .getCharacters().getFirst();
        assertThat(character.getFirstPassive()).isEqualTo("IRON_BODY");
        assertThat(character.getCreatedBy()).isEqualTo(playerPublicId);
        assertThat(character.getUpdatedBy()).isEqualTo(SystemActor.GAME_SERVER.actorId());
    }

    private JwtRequestPostProcessor playerToken() {
        return jwt()
                .jwt(token -> token.subject("iam-" + playerPublicId)
                        .claim(PublicIdClaim.CLAIM, playerPublicId.toString())
                        .claim(RoleClaimConverter.ROLES_CLAIM, List.of(RoleConstants.PLAYER)))
                .authorities(new RoleClaimConverter());
    }

    /** The game server's service-account token, as Keycloak issues it: {@code sub} and {@code roles}, no {@code public_id}. */
    private static JwtRequestPostProcessor gameServerToken() {
        return jwt()
                .jwt(token -> token.subject("service-account-tombtale-game-server")
                        .claim(RoleClaimConverter.ROLES_CLAIM, List.of(RoleConstants.GAME_SERVER)))
                .authorities(new RoleClaimConverter());
    }
}
