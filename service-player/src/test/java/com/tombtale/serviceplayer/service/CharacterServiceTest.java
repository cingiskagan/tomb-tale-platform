package com.tombtale.serviceplayer.service;

import com.tombtale.commons.outbox.OutboxEventRepository;
import com.tombtale.serviceplayer.domain.ProgressKind;
import com.tombtale.serviceplayer.dto.CharacterDetailResponse;
import com.tombtale.serviceplayer.dto.CharacterResponse;
import com.tombtale.serviceplayer.dto.Loadout;
import com.tombtale.serviceplayer.dto.ProgressEntry;
import com.tombtale.serviceplayer.dto.ProgressReportRequest;
import com.tombtale.serviceplayer.dto.UpdateCharacterStatsRequest;
import com.tombtale.serviceplayer.entity.GameCharacter;
import com.tombtale.serviceplayer.entity.Player;
import com.tombtale.serviceplayer.repository.PlayerRepository;
import com.tombtale.serviceplayer.support.FixedAuthorTestBase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.fail;

/**
 * A character's progress on a real Postgres. Every call commits, as a request's would, so each test removes its player.
 */
@SpringBootTest
@ActiveProfiles("test")
@SuppressWarnings("PMD.TooManyMethods")
class CharacterServiceTest extends FixedAuthorTestBase {

    private static final String STAFF = "STAFF";
    private static final String HEAL = "HEAL";
    private static final String THORNS = "THORNS";
    private static final String IRON_BODY = "IRON_BODY";
    private static final String MELEE = "ONE_HANDED_MELEE";
    private static final int THREE = 3;
    private static final int FOUR = 4;
    private static final int SEVEN = 7;
    private static final long SOME_XP = 120L;
    private static final long MORE_XP = 900L;
    private static final Duration WAIT = Duration.ofSeconds(10);
    private static final Duration POLL = Duration.ofMillis(20);

    @Autowired
    private CharacterService characterService;

    @Autowired
    private PlayerService playerService;

    @Autowired
    private PlayerRepository playerRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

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
        playerRepository.findByPublicIdWithCharacters(playerPublicId).ifPresent(player -> {
            outboxEventRepository.deleteAll(outboxEventRepository.findAll().stream()
                    .filter(event -> event.getAggregateId().equals(playerPublicId)
                            || event.getAggregateId().equals(characterPublicId))
                    .toList());
            playerRepository.delete(player);
        });
    }

    /** A new character has no rows and is at level 1. */
    @Test
    void aNewCharacterHasNoRowsAndLevelOne() {
        assertThat(characterService.listCharacters(playerPublicId)).singleElement().satisfies(character -> {
            assertThat(character.characterLevel()).isEqualTo(1);
            assertThat(character.progress()).isEmpty();
        });
    }

    /** The admin's edit creates missing rows, updates listed ones and leaves the others. */
    @Test
    void theAdminsEditSetsTheListedRowsAndLeavesTheOthers() {
        update(row(ProgressKind.WEAPON_TYPE, STAFF, SOME_XP, THREE), row(ProgressKind.SKILL, HEAL, SOME_XP, SEVEN));

        CharacterDetailResponse answer = update(row(ProgressKind.WEAPON_TYPE, STAFF, MORE_XP, FOUR),
                row(ProgressKind.PASSIVE, IRON_BODY, SOME_XP, 2));

        List<ProgressEntry> expected = List.of(
                row(ProgressKind.WEAPON_TYPE, STAFF, MORE_XP, FOUR),
                row(ProgressKind.SKILL, HEAL, SOME_XP, SEVEN),
                row(ProgressKind.PASSIVE, IRON_BODY, SOME_XP, 2));
        assertThat(answer.progress()).containsExactlyElementsOf(expected);
        assertThat(answer.characterLevel()).isEqualTo(FOUR);
        assertThat(characterService.listCharacters(playerPublicId)).singleElement().satisfies(stored -> {
            assertThat(stored.progress()).containsExactlyElementsOf(expected);
            assertThat(stored.characterLevel()).isEqualTo(FOUR);
        });
    }

    /** A kind and code listed twice is a 400, and nothing is written. */
    @Test
    void aKindAndCodeListedTwiceIsRefused() {
        assertThatThrownBy(() -> update(row(ProgressKind.SKILL, HEAL, SOME_XP, 2), row(ProgressKind.SKILL, HEAL, MORE_XP, THREE)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));

        assertThat(characterService.listCharacters(playerPublicId).getFirst().progress()).isEmpty();
    }

    /** An unknown character, or another player's, is a 404. */
    @Test
    void anUnknownCharacterIsNotFound() {
        UpdateCharacterStatsRequest request = new UpdateCharacterStatsRequest(List.of(row(ProgressKind.SKILL, HEAL, 0L, 1)));

        assertThatThrownBy(() -> characterService.updateCharacterStats(playerPublicId, UUID.randomUUID(), request))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> characterService.updateCharacterStats(UUID.randomUUID(), characterPublicId, request))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    /** An unknown player's characters are a 404, not an empty list. */
    @Test
    void listCharactersOfAnUnknownPlayerIsNotFound() {
        UUID unknown = UUID.randomUUID();

        assertThatThrownBy(() -> characterService.listCharacters(unknown))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Player not found");
    }

    /** A player's characters come back oldest first. */
    @Test
    void listCharactersReturnsThemOldestFirst() {
        Player player = playerRepository.findByPublicIdWithCharacters(playerPublicId).orElseThrow();
        player.addCharacter(GameCharacter.builder().name("Younger").build());
        playerRepository.save(player);

        assertThat(characterService.listCharacters(playerPublicId))
                .extracting(CharacterDetailResponse::name)
                .containsExactly(player.getDisplayName(), "Younger");
    }

    /** The profile, read outside a transaction, carries the character level and each character once. */
    @Test
    void theProfileCarriesTheCharacterLevel() {
        update(row(ProgressKind.WEAPON_TYPE, STAFF, SOME_XP, THREE), row(ProgressKind.WEAPON_TYPE, MELEE, SOME_XP, FOUR),
                row(ProgressKind.SKILL, HEAL, SOME_XP, SEVEN));

        List<CharacterResponse> characters = playerService.getOrCreatePlayer(playerPublicId, "iam-" + playerPublicId).characters();

        assertThat(characters).singleElement()
                .satisfies(character -> assertThat(character.characterLevel()).isEqualTo(FOUR));
    }

    /** A second edit of a new row waits for the first to commit, then updates the row the first created. */
    @Test
    void aSecondEditWaitsForTheFirstAndUpdatesItsRow() throws Exception {
        CompletableFuture<CharacterDetailResponse> second = new TransactionTemplate(transactionManager).execute(first -> {
            update(row(ProgressKind.WEAPON_TYPE, STAFF, SOME_XP, THREE));
            CompletableFuture<CharacterDetailResponse> waiting = CompletableFuture.supplyAsync(
                    () -> update(row(ProgressKind.WEAPON_TYPE, STAFF, MORE_XP, FOUR)));
            awaitALockWait();
            return waiting;
        });

        assertThat(second.get(WAIT.toSeconds(), TimeUnit.SECONDS).progress())
                .containsExactly(row(ProgressKind.WEAPON_TYPE, STAFF, MORE_XP, FOUR));
    }

    /** A report sets its rows and its number, and the next one leaves the rows it does not list. */
    @Test
    void aReportSetsItsRowsAndItsNumber() {
        report(1, row(ProgressKind.WEAPON_TYPE, STAFF, SOME_XP, THREE), row(ProgressKind.SKILL, HEAL, SOME_XP, SEVEN));
        report(2, row(ProgressKind.WEAPON_TYPE, STAFF, MORE_XP, FOUR));

        assertThat(characterService.listCharacters(playerPublicId)).singleElement().satisfies(stored -> {
            assertThat(stored.progress()).containsExactly(
                    row(ProgressKind.WEAPON_TYPE, STAFF, MORE_XP, FOUR), row(ProgressKind.SKILL, HEAL, SOME_XP, SEVEN));
            assertThat(stored.lastReportNumber()).isEqualTo(2);
            assertThat(stored.characterLevel()).isEqualTo(FOUR);
        });
    }

    /** A report with no rows still raises the number. */
    @Test
    void aReportWithNoRowsRaisesTheNumber() {
        report(1);

        assertThat(characterService.listCharacters(playerPublicId)).singleElement().satisfies(stored -> {
            assertThat(stored.progress()).isEmpty();
            assertThat(stored.lastReportNumber()).isEqualTo(1);
        });
    }

    /** The same report sent twice changes nothing the second time, even with other totals. */
    @Test
    void aRepeatedReportChangesNothing() {
        report(1, row(ProgressKind.WEAPON_TYPE, STAFF, SOME_XP, THREE));
        report(1, row(ProgressKind.WEAPON_TYPE, STAFF, MORE_XP, FOUR), row(ProgressKind.SKILL, HEAL, SOME_XP, 2));

        assertStored(1, row(ProgressKind.WEAPON_TYPE, STAFF, SOME_XP, THREE));
    }

    /** A report older than the last one applied changes nothing. */
    @Test
    void aLateReportChangesNothing() {
        report(THREE, row(ProgressKind.WEAPON_TYPE, STAFF, MORE_XP, FOUR));
        report(2, row(ProgressKind.WEAPON_TYPE, STAFF, SOME_XP, THREE));

        assertStored(THREE, row(ProgressKind.WEAPON_TYPE, STAFF, MORE_XP, FOUR));
    }

    /** A report that waits for a newer one holding the lock finds the newer number and changes nothing. */
    @Test
    void aReportThatWaitsBehindANewerOneChangesNothing() throws Exception {
        CompletableFuture<Void> older = new TransactionTemplate(transactionManager).execute(newer -> {
            report(THREE, row(ProgressKind.WEAPON_TYPE, STAFF, MORE_XP, FOUR));
            CompletableFuture<Void> waiting = CompletableFuture.runAsync(
                    () -> report(2, row(ProgressKind.WEAPON_TYPE, STAFF, SOME_XP, THREE), row(ProgressKind.SKILL, HEAL, SOME_XP, 2)));
            awaitALockWait();
            return waiting;
        });

        older.get(WAIT.toSeconds(), TimeUnit.SECONDS);
        assertStored(THREE, row(ProgressKind.WEAPON_TYPE, STAFF, MORE_XP, FOUR));
    }

    /** A report for an unknown character, or another player's, is a 404. */
    @Test
    void aReportForAnUnknownCharacterIsNotFound() {
        ProgressReportRequest request = new ProgressReportRequest(1L, List.of());

        assertThatThrownBy(() -> characterService.applyProgressReport(playerPublicId, UUID.randomUUID(), request))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> characterService.applyProgressReport(UUID.randomUUID(), characterPublicId, request))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    /** A report listing a kind and code twice is a 400, and neither its rows nor its number are kept. */
    @Test
    void aReportListingAKindAndCodeTwiceIsRefused() {
        assertThatThrownBy(() -> report(1, row(ProgressKind.SKILL, HEAL, SOME_XP, 2), row(ProgressKind.SKILL, HEAL, MORE_XP, THREE)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));

        assertStored(0);
    }

    /** A new character has empty slots; a save sets all three, and a later one with nulls clears them. */
    @Test
    void aLoadoutSaveSetsAndClearsTheSlots() {
        assertThat(loadout()).isEqualTo(new Loadout(null, null, null));

        characterService.saveLoadout(playerPublicId, characterPublicId, new Loadout(IRON_BODY, THORNS, HEAL));
        assertThat(loadout()).isEqualTo(new Loadout(IRON_BODY, THORNS, HEAL));

        characterService.saveLoadout(playerPublicId, characterPublicId, new Loadout(null, THORNS, null));
        assertThat(loadout()).isEqualTo(new Loadout(null, THORNS, null));
    }

    /** Two equal passives are a 400 and the slots stay as they were. */
    @Test
    void aLoadoutWithEqualPassivesIsRefused() {
        characterService.saveLoadout(playerPublicId, characterPublicId, new Loadout(IRON_BODY, null, null));

        assertThatThrownBy(() -> characterService.saveLoadout(
                playerPublicId, characterPublicId, new Loadout(THORNS, THORNS, null)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThat(loadout()).isEqualTo(new Loadout(IRON_BODY, null, null));
    }

    /** A loadout for an unknown character, or another player's, is a 404. */
    @Test
    void aLoadoutForAnUnknownCharacterIsNotFound() {
        Loadout empty = new Loadout(null, null, null);

        assertThatThrownBy(() -> characterService.saveLoadout(playerPublicId, UUID.randomUUID(), empty))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> characterService.saveLoadout(UUID.randomUUID(), characterPublicId, empty))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    private Loadout loadout() {
        return characterService.listCharacters(playerPublicId).getFirst().loadout();
    }

    private void report(long reportNumber, ProgressEntry... rows) {
        characterService.applyProgressReport(playerPublicId, characterPublicId,
                new ProgressReportRequest(reportNumber, List.of(rows)));
    }

    private void assertStored(long lastReportNumber, ProgressEntry... rows) {
        assertThat(characterService.listCharacters(playerPublicId)).singleElement().satisfies(stored -> {
            assertThat(stored.progress()).containsExactly(rows);
            assertThat(stored.lastReportNumber()).isEqualTo(lastReportNumber);
        });
    }

    private CharacterDetailResponse update(ProgressEntry... rows) {
        return characterService.updateCharacterStats(playerPublicId, characterPublicId,
                new UpdateCharacterStatsRequest(List.of(rows)));
    }

    private static ProgressEntry row(ProgressKind kind, String code, long experiencePoints, int level) {
        return new ProgressEntry(kind, code, experiencePoints, level);
    }

    /** Returns once some transaction waits for a lock another one holds, which here only the second write can do. */
    private void awaitALockWait() {
        long deadline = System.nanoTime() + WAIT.toNanos();
        while (jdbcTemplate.queryForObject("select count(*) from pg_locks where not granted", Long.class) == 0) {
            if (System.nanoTime() > deadline) {
                fail("The second write never waited for the character lock");
            }
            LockSupport.parkNanos(POLL.toNanos());
        }
    }
}
