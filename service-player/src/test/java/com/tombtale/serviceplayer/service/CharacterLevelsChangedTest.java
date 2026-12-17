package com.tombtale.serviceplayer.service;

import com.tombtale.commons.entity.OutboxEvent;
import com.tombtale.commons.outbox.OutboxEventRepository;
import com.tombtale.serviceplayer.domain.ProgressKind;
import com.tombtale.serviceplayer.dto.Loadout;
import com.tombtale.serviceplayer.dto.ProgressEntry;
import com.tombtale.serviceplayer.dto.UpdateCharacterStatsRequest;
import com.tombtale.serviceplayer.dto.event.CharacterLevelsChangedPayload;
import com.tombtale.serviceplayer.dto.event.ProgressReportedPayload;
import com.tombtale.serviceplayer.repository.PlayerRepository;
import com.tombtale.serviceplayer.support.FixedAuthorTestBase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A character's progress version and its {@code character.levels-changed} outbox rows, on a real Postgres.
 */
@SpringBootTest
@ActiveProfiles("test")
@SuppressWarnings("PMD.TooManyMethods")
class CharacterLevelsChangedTest extends FixedAuthorTestBase {

    private static final String STAFF = "STAFF";
    private static final String MELEE = "ONE_HANDED_MELEE";
    private static final String HEAL = "HEAL";
    private static final String IRON_BODY = "IRON_BODY";
    private static final int THREE = 3;
    private static final int FOUR = 4;
    private static final int SEVEN = 7;
    private static final long SOME_XP = 120L;
    private static final long MORE_XP = 900L;

    @Autowired
    private CharacterService characterService;

    @Autowired
    private PlayerService playerService;

    @Autowired
    private PlayerRepository playerRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private final UUID sessionId = UUID.randomUUID();
    private UUID playerPublicId;
    private UUID characterPublicId;

    @BeforeEach
    void aPlayerWithOneCharacter() {
        playerPublicId = UUID.randomUUID();
        characterPublicId = playerService.getOrCreatePlayer(playerPublicId, "iam-" + playerPublicId)
                .characters().getFirst().publicId();
    }

    @AfterEach
    void removeCommittedRows() {
        outboxEventRepository.deleteAll(outboxEventRepository.findAll().stream()
                .filter(event -> event.getAggregateId().equals(playerPublicId)
                        || event.getAggregateId().equals(characterPublicId))
                .toList());
        playerRepository.findByPublicIdWithCharacters(playerPublicId).ifPresent(playerRepository::delete);
    }

    /** An admin edit that raises a weapon level publishes every weapon level, the character level and the version. */
    @Test
    void anAdminEditThatRaisesAWeaponLevelPublishesTheLevels() {
        update(row(ProgressKind.WEAPON_TYPE, STAFF, SOME_XP, THREE), row(ProgressKind.WEAPON_TYPE, MELEE, SOME_XP, 2),
                row(ProgressKind.SKILL, HEAL, SOME_XP, SEVEN));

        assertThat(levelEvents()).singleElement().satisfies(event -> {
            assertThat(event.getEventVersion()).isEqualTo(1);
            JsonNode data = objectMapper.readTree(event.getPayload());
            assertThat(data.get("weaponLevels")).isEqualTo(objectMapper.valueToTree(Map.of(MELEE, 2, STAFF, THREE)));
            assertThat(data.get("characterPublicId").asString()).isEqualTo(characterPublicId.toString());
            assertThat(data.get("playerPublicId").asString()).isEqualTo(playerPublicId.toString());
            assertThat(data.get("characterLevel").asInt()).isEqualTo(THREE);
            assertThat(data.get("version").asLong()).isEqualTo(1);
        });
        assertThat(progressVersion()).isEqualTo(1);
    }

    /** A skill edit raises the version and publishes nothing, and a loadout save leaves the version. */
    @Test
    void aSkillEditRaisesTheVersionAndPublishesNothing() {
        update(row(ProgressKind.SKILL, HEAL, SOME_XP, SEVEN));
        characterService.saveLoadout(playerPublicId, characterPublicId, new Loadout(IRON_BODY, null, HEAL));

        assertThat(levelEvents()).isEmpty();
        assertThat(progressVersion()).isEqualTo(1);
    }

    /** An applied report that raises a weapon level publishes, and one with XP that moves no level does not. */
    @Test
    void anAppliedReportPublishesOnlyWhenAWeaponLevelMoves() {
        report(1, row(ProgressKind.WEAPON_TYPE, STAFF, SOME_XP, THREE));
        report(2, row(ProgressKind.WEAPON_TYPE, STAFF, MORE_XP, THREE));

        assertThat(levelEvents()).singleElement()
                .satisfies(event -> assertThat(objectMapper.readTree(event.getPayload()).get("version").asLong()).isEqualTo(1));
        assertThat(progressVersion()).isEqualTo(2);
    }

    /** An ignored report publishes nothing and leaves the version. */
    @Test
    void anIgnoredReportPublishesNothingAndLeavesTheVersion() {
        report(2, row(ProgressKind.WEAPON_TYPE, STAFF, SOME_XP, THREE));
        report(1, row(ProgressKind.WEAPON_TYPE, STAFF, MORE_XP, FOUR));

        assertThat(levelEvents()).hasSize(1);
        assertThat(progressVersion()).isEqualTo(1);
    }

    /** Two level changes in a row, an admin's and a report's, carry rising versions. */
    @Test
    void twoLevelChangesCarryRisingVersions() {
        update(row(ProgressKind.WEAPON_TYPE, STAFF, SOME_XP, THREE));
        report(1, row(ProgressKind.WEAPON_TYPE, STAFF, MORE_XP, FOUR));

        assertThat(levelEvents())
                .extracting(event -> objectMapper.readTree(event.getPayload()).get("version").asLong())
                .containsExactly(1L, 2L);
    }

    /** A first weapon row at level 1 changes the weapon levels, so it publishes, though the character level stays 1. */
    @Test
    void aFirstWeaponRowAtLevelOnePublishes() {
        update(row(ProgressKind.WEAPON_TYPE, STAFF, 0L, 1));

        assertThat(levelEvents()).singleElement().satisfies(event -> {
            JsonNode data = objectMapper.readTree(event.getPayload());
            assertThat(data.get("weaponLevels")).isEqualTo(objectMapper.valueToTree(Map.of(STAFF, 1)));
            assertThat(data.get("characterLevel").asInt()).isEqualTo(1);
        });
    }

    private List<OutboxEvent> levelEvents() {
        return outboxEventRepository.findAll().stream()
                .filter(event -> event.getAggregateId().equals(characterPublicId))
                .filter(event -> CharacterLevelsChangedPayload.EVENT_TYPE.equals(event.getEventType()))
                .sorted(Comparator.comparing(OutboxEvent::getId))
                .toList();
    }

    private long progressVersion() {
        return jdbcTemplate.queryForObject(
                "select progress_version from player.characters where public_id = ?", Long.class, characterPublicId);
    }

    private void report(long reportNumber, ProgressEntry... rows) {
        characterService.applyProgressReport(
                new ProgressReportedPayload(playerPublicId, characterPublicId, sessionId, reportNumber, List.of(rows)));
    }

    private void update(ProgressEntry... rows) {
        characterService.updateCharacterStats(playerPublicId, characterPublicId,
                new UpdateCharacterStatsRequest(List.of(rows)));
    }

    private static ProgressEntry row(ProgressKind kind, String code, long experiencePoints, int level) {
        return new ProgressEntry(kind, code, experiencePoints, level);
    }
}
