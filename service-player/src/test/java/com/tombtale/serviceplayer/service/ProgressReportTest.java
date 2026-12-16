package com.tombtale.serviceplayer.service;

import com.tombtale.commons.outbox.OutboxEventRepository;
import com.tombtale.serviceplayer.domain.ProgressKind;
import com.tombtale.serviceplayer.dto.ProgressEntry;
import com.tombtale.serviceplayer.dto.UpdateCharacterStatsRequest;
import com.tombtale.serviceplayer.dto.event.ProgressReportedPayload;
import com.tombtale.serviceplayer.repository.PlayerRepository;
import com.tombtale.serviceplayer.support.FixedAuthorTestBase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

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
 * The game server's progress reports, applied as session gains on a real Postgres. Every call commits.
 */
@SpringBootTest
@ActiveProfiles("test")
@SuppressWarnings("PMD.TooManyMethods")
class ProgressReportTest extends FixedAuthorTestBase {

    private static final String STAFF = "STAFF";
    private static final String HEAL = "HEAL";
    private static final int THREE = 3;
    private static final int FIVE = 5;
    private static final long FORTY = 40L;
    private static final long HUNDRED = 100L;
    private static final long HUNDRED_FIFTY = 150L;
    private static final long TWO_HUNDRED = 200L;
    private static final long THOUSAND = 1000L;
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

    private final UUID session = UUID.randomUUID();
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

    /** Each report adds what each row gained since the session's last one, and an unchanged row adds nothing. */
    @Test
    void aReportAddsTheGainSinceTheSessionsLastReport() {
        report(session, 1, row(ProgressKind.WEAPON_TYPE, STAFF, HUNDRED, 2), row(ProgressKind.SKILL, HEAL, FORTY, 1));
        report(session, 2, row(ProgressKind.WEAPON_TYPE, STAFF, HUNDRED_FIFTY, THREE), row(ProgressKind.SKILL, HEAL, FORTY, 1));
        report(session, THREE, row(ProgressKind.WEAPON_TYPE, STAFF, HUNDRED_FIFTY, THREE), row(ProgressKind.SKILL, HEAL, HUNDRED, 2));

        assertStored(row(ProgressKind.WEAPON_TYPE, STAFF, HUNDRED_FIFTY, THREE), row(ProgressKind.SKILL, HEAL, HUNDRED, 2));
    }

    /** A report that leaves out a row of its session's earlier ones is refused, so the newest holds every gain. */
    @Test
    void aReportThatLeavesOutARowIsRefused() {
        report(session, 1, row(ProgressKind.WEAPON_TYPE, STAFF, HUNDRED, 2));

        assertThatThrownBy(() -> report(session, 2, row(ProgressKind.SKILL, HEAL, FORTY, 1)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class)
                .hasMessageContaining("WEAPON_TYPE STAFF");

        assertStored(row(ProgressKind.WEAPON_TYPE, STAFF, HUNDRED, 2));
        assertThat(progressVersion()).isEqualTo(1);
    }

    /** A repeated report and a late one change nothing, whatever gains they carry. */
    @Test
    void aRepeatAndALateReportChangeNothing() {
        report(session, 2, row(ProgressKind.WEAPON_TYPE, STAFF, HUNDRED, 2));
        report(session, 2, row(ProgressKind.WEAPON_TYPE, STAFF, TWO_HUNDRED, THREE));
        report(session, 1, row(ProgressKind.WEAPON_TYPE, STAFF, FORTY, FIVE));

        assertStored(row(ProgressKind.WEAPON_TYPE, STAFF, HUNDRED, 2));
        assertThat(progressVersion()).isEqualTo(1);
    }

    /** A session's late report, applied after a newer session's first, still adds its gain: neither is lost. */
    @Test
    void twoSessionsBothAddTheirGains() {
        UUID newer = UUID.randomUUID();

        report(session, 1, row(ProgressKind.WEAPON_TYPE, STAFF, HUNDRED, 2));
        report(newer, 1, row(ProgressKind.WEAPON_TYPE, STAFF, FORTY, 2));
        report(session, 2, row(ProgressKind.WEAPON_TYPE, STAFF, HUNDRED_FIFTY, THREE));

        assertStored(row(ProgressKind.WEAPON_TYPE, STAFF, HUNDRED_FIFTY + FORTY, THREE));
    }

    /** A reported level below the stored one leaves the stored one. */
    @Test
    void aLowerReportedLevelDoesNotLowerTheStoredOne() {
        update(row(ProgressKind.WEAPON_TYPE, STAFF, 0L, FIVE));

        report(session, 1, row(ProgressKind.WEAPON_TYPE, STAFF, FORTY, 2));

        assertStored(row(ProgressKind.WEAPON_TYPE, STAFF, FORTY, FIVE));
    }

    /** An admin's XP edit during play stays: the next report adds only its gain. */
    @Test
    void anAdminsXpEditSurvivesTheNextReport() {
        report(session, 1, row(ProgressKind.WEAPON_TYPE, STAFF, HUNDRED, 2));
        update(row(ProgressKind.WEAPON_TYPE, STAFF, THOUSAND, 2));

        report(session, 2, row(ProgressKind.WEAPON_TYPE, STAFF, HUNDRED_FIFTY, 2));

        assertStored(row(ProgressKind.WEAPON_TYPE, STAFF, THOUSAND + HUNDRED_FIFTY - HUNDRED, 2));
    }

    /** A gain below the session's last one is refused, and neither its rows nor its number are kept. */
    @Test
    void aFallingGainIsRefusedWithNothingWritten() {
        report(session, 1, row(ProgressKind.WEAPON_TYPE, STAFF, HUNDRED, 2));

        assertThatThrownBy(() -> report(session, 2,
                row(ProgressKind.SKILL, HEAL, FORTY, 1), row(ProgressKind.WEAPON_TYPE, STAFF, FORTY, 2)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);

        assertStored(row(ProgressKind.WEAPON_TYPE, STAFF, HUNDRED, 2));
        assertThat(progressVersion()).isEqualTo(1);
        report(session, 2, row(ProgressKind.WEAPON_TYPE, STAFF, HUNDRED_FIFTY, 2));
        assertStored(row(ProgressKind.WEAPON_TYPE, STAFF, HUNDRED_FIFTY, 2));
    }

    /** A broken report is refused for the DLQ: a row twice, a bad code, XP below 0, level below 1, number below 1. */
    @Test
    void aBrokenReportIsRefused() {
        List<ProgressReportedPayload> broken = List.of(
                payload(session, 1, row(ProgressKind.SKILL, HEAL, FORTY, 1), row(ProgressKind.SKILL, HEAL, HUNDRED, 1)),
                payload(session, 1, row(ProgressKind.SKILL, "heal", FORTY, 1)),
                payload(session, 1, row(ProgressKind.SKILL, HEAL, -1L, 1)),
                payload(session, 1, row(ProgressKind.SKILL, HEAL, FORTY, 0)),
                payload(session, 0, row(ProgressKind.SKILL, HEAL, FORTY, 1)));

        broken.forEach(report -> assertThatThrownBy(() -> characterService.applyProgressReport(report))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class));
        assertStored();
    }

    /** A report for an unknown character, or another player's, is refused for the DLQ. */
    @Test
    void aReportForAnUnknownCharacterIsRefused() {
        ProgressReportedPayload unknownCharacter =
                new ProgressReportedPayload(playerPublicId, UUID.randomUUID(), session, 1L, List.of());
        ProgressReportedPayload otherPlayer =
                new ProgressReportedPayload(UUID.randomUUID(), characterPublicId, session, 1L, List.of());

        assertThatThrownBy(() -> characterService.applyProgressReport(unknownCharacter))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        assertThatThrownBy(() -> characterService.applyProgressReport(otherPlayer))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
    }

    /** A session's second report that waits behind its first adds only the difference, so the gain counts once. */
    @Test
    void aNewerReportWaitingBehindTheFirstCountsTheGainOnce() throws Exception {
        CompletableFuture<Void> newer = new TransactionTemplate(transactionManager).execute(first -> {
            report(session, 1, row(ProgressKind.WEAPON_TYPE, STAFF, HUNDRED, 2));
            CompletableFuture<Void> waiting = CompletableFuture.runAsync(
                    () -> report(session, 2, row(ProgressKind.WEAPON_TYPE, STAFF, TWO_HUNDRED, 2)));
            awaitALockWait();
            return waiting;
        });

        newer.get(WAIT.toSeconds(), TimeUnit.SECONDS);
        assertStored(row(ProgressKind.WEAPON_TYPE, STAFF, TWO_HUNDRED, 2));
    }

    /** A late report that waits behind a newer one of its session changes nothing. */
    @Test
    void aLateReportWaitingBehindANewerOneChangesNothing() throws Exception {
        CompletableFuture<Void> late = new TransactionTemplate(transactionManager).execute(newer -> {
            report(session, 2, row(ProgressKind.WEAPON_TYPE, STAFF, TWO_HUNDRED, 2));
            CompletableFuture<Void> waiting = CompletableFuture.runAsync(
                    () -> report(session, 1, row(ProgressKind.WEAPON_TYPE, STAFF, HUNDRED, 2)));
            awaitALockWait();
            return waiting;
        });

        late.get(WAIT.toSeconds(), TimeUnit.SECONDS);
        assertStored(row(ProgressKind.WEAPON_TYPE, STAFF, TWO_HUNDRED, 2));
    }

    private void report(UUID sessionId, long reportNumber, ProgressEntry... gains) {
        characterService.applyProgressReport(payload(sessionId, reportNumber, gains));
    }

    private ProgressReportedPayload payload(UUID sessionId, long reportNumber, ProgressEntry... gains) {
        return new ProgressReportedPayload(playerPublicId, characterPublicId, sessionId, reportNumber, List.of(gains));
    }

    private void update(ProgressEntry... rows) {
        characterService.updateCharacterStats(playerPublicId, characterPublicId,
                new UpdateCharacterStatsRequest(List.of(rows)));
    }

    private void assertStored(ProgressEntry... rows) {
        assertThat(characterService.listCharacters(playerPublicId).getFirst().progress()).containsExactly(rows);
    }

    private long progressVersion() {
        return jdbcTemplate.queryForObject(
                "select progress_version from player.characters where public_id = ?", Long.class, characterPublicId);
    }

    private static ProgressEntry row(ProgressKind kind, String code, long experiencePoints, int level) {
        return new ProgressEntry(kind, code, experiencePoints, level);
    }

    /** Returns once some transaction waits for a lock another one holds, which here only the second report can do. */
    private void awaitALockWait() {
        long deadline = System.nanoTime() + WAIT.toNanos();
        while (jdbcTemplate.queryForObject("select count(*) from pg_locks where not granted", Long.class) == 0) {
            if (System.nanoTime() > deadline) {
                fail("The second report never waited for the character lock");
            }
            LockSupport.parkNanos(POLL.toNanos());
        }
    }
}
