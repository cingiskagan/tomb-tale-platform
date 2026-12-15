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
 * Who a progress report names as its author, from the game server's token through the real auditor to the rows.
 * Not a {@code FixedAuthorTestBase}: its stand-in auditor would hide a token the real one refuses.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@SuppressWarnings("PMD.TooManyStaticImports")
class ProgressReportAuthorTest extends PostgresTestBase {

    private static final String REPORT_BODY = """
            { "reportNumber": 1,
              "progress": [ { "kind": "WEAPON_TYPE", "code": "STAFF", "experiencePoints": 100, "level": 2 } ] }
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

    /** A game server token with no public_id applies its report, and every row it writes names the game server. */
    @Test
    void aReportFromTheGameServersTokenNamesTheGameServer() throws Exception {
        String profile = mockMvc.perform(post("/api/v1/players/me").with(playerToken()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String characterPublicId = JsonPath.read(profile, "$.characters[0].publicId");

        mockMvc.perform(put("/api/v1/players/" + playerPublicId + "/characters/" + characterPublicId + "/progress")
                .with(gameServerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(REPORT_BODY))
                .andExpect(status().isNoContent());

        UUID gameServer = SystemActor.GAME_SERVER.actorId();
        GameCharacter character = playerRepository.findByPublicIdWithCharacters(playerPublicId).orElseThrow()
                .getCharacters().getFirst();
        assertThat(character.getLastReportNumber()).isEqualTo(1);
        assertThat(character.getCreatedBy()).isEqualTo(playerPublicId);
        assertThat(character.getUpdatedBy()).isEqualTo(gameServer);
        assertThat(character.getProgress()).singleElement().satisfies(row -> {
            assertThat(row.getCreatedBy()).isEqualTo(gameServer);
            assertThat(row.getUpdatedBy()).isEqualTo(gameServer);
        });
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
