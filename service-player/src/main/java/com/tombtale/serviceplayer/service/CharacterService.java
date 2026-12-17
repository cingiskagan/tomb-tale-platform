package com.tombtale.serviceplayer.service;

import com.tombtale.commons.outbox.OutboxService;
import com.tombtale.serviceplayer.dto.CharacterDetailResponse;
import com.tombtale.serviceplayer.dto.Loadout;
import com.tombtale.serviceplayer.dto.ProgressEntry;
import com.tombtale.serviceplayer.dto.UpdateCharacterStatsRequest;
import com.tombtale.serviceplayer.dto.event.CharacterLevelsChangedPayload;
import com.tombtale.serviceplayer.dto.event.ProgressReportedPayload;
import com.tombtale.serviceplayer.entity.GameCharacter;
import com.tombtale.serviceplayer.entity.Player;
import com.tombtale.serviceplayer.entity.ProgressSession;
import com.tombtale.serviceplayer.mapper.CharacterMapper;
import com.tombtale.serviceplayer.repository.CharacterRepository;
import com.tombtale.serviceplayer.repository.PlayerRepository;
import com.tombtale.serviceplayer.repository.ProgressSessionRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.UUID;

/**
 * Business-logic layer for character operations.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CharacterService {

    private final CharacterRepository characterRepository;
    private final PlayerRepository playerRepository;
    private final CharacterMapper characterMapper;
    private final OutboxService outboxService;
    private final ProgressSessionRepository progressSessionRepository;
    private final Validator validator;

    /** A player's characters with every progress row, oldest first. Creates nothing: an unknown player gets 404. */
    public List<CharacterDetailResponse> listCharacters(UUID playerPublicId) {
        Player player = playerRepository.findByPublicIdWithCharacters(playerPublicId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Player not found: " + playerPublicId));
        return player.getCharacters().stream()
                .map(characterMapper::toDetailResponse)
                .toList();
    }

    /**
     * Sets each listed kind and code's XP and level, creating a missing row, and leaves the others.
     *
     * @param playerPublicId    the public ID of the player who owns the character
     * @param characterPublicId the public ID of the character
     * @param request           the rows to set
     * @return the character with every progress row
     * @throws ResponseStatusException 400 if a kind and code repeat, 404 if the player has no such character
     */
    @Transactional
    public CharacterDetailResponse updateCharacterStats(
            UUID playerPublicId, UUID characterPublicId, UpdateCharacterStatsRequest request) {
        refuseRepeatedRows(request.progress());
        GameCharacter character = lockCharacter(playerPublicId, characterPublicId);
        changeProgress(playerPublicId, character, () -> request.progress().forEach(
                row -> character.setProgress(row.kind(), row.code(), row.experiencePoints(), row.level())));
        return characterMapper.toDetailResponse(character);
    }

    /**
     * Adds the XP each row gained since the session's previous report and keeps the higher level, once per report
     * number: a repeat or a late report changes nothing. Runs as the report consumer.
     *
     * @param report the game server's report
     * @throws AmqpRejectAndDontRequeueException for a broken report or an unknown character, which no retry can fix
     */
    @Transactional
    public void applyProgressReport(ProgressReportedPayload report) {
        refuseBrokenReport(report);
        GameCharacter character = characterRepository.findForUpdate(report.characterPublicId(), report.playerPublicId())
                .orElseThrow(() -> new AmqpRejectAndDontRequeueException(
                        "Character not found or not the player's: " + report.characterPublicId()));
        ProgressSession session = progressSessionRepository.findByCharacterAndSessionId(character, report.sessionId())
                .orElseGet(() -> ProgressSession.builder().character(character).sessionId(report.sessionId()).build());
        if (report.reportNumber() <= session.getLastReportNumber()) {
            log.info("Ignoring report {} of session {}: {} is already applied",
                    report.reportNumber(), report.sessionId(), session.getLastReportNumber());
            return;
        }
        // Each report repeats the session's rows, so the newest holds every gain of a late one it ignores.
        session.leftOut(report.gains()).ifPresent(row -> {
            throw new AmqpRejectAndDontRequeueException(row + " is left out of report " + report.reportNumber()
                    + " of session " + report.sessionId());
        });
        changeProgress(report.playerPublicId(), character, () -> report.gains().forEach(row -> {
            long added = row.experiencePoints() - session.lastGain(row.kind(), row.code());
            if (added < 0) {
                throw new AmqpRejectAndDontRequeueException(row.kind() + " " + row.code() + "'s gain fell in session "
                        + report.sessionId());
            }
            character.addProgress(row.kind(), row.code(), added, row.level());
        }));
        session.record(report.reportNumber(), report.gains());
        progressSessionRepository.save(session);
    }

    /**
     * Replaces the character's three slots, a null clearing one.
     *
     * @param playerPublicId    the public ID of the player who owns the character
     * @param characterPublicId the public ID of the character
     * @param loadout           the new slots
     * @throws ResponseStatusException 400 if both passives are the same code, 404 if the player has no such character
     */
    @Transactional
    public void saveLoadout(UUID playerPublicId, UUID characterPublicId, Loadout loadout) {
        if (loadout.firstPassive() != null && loadout.firstPassive().equals(loadout.secondPassive())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Both passives are " + loadout.firstPassive());
        }
        GameCharacter character = lockCharacter(playerPublicId, characterPublicId);
        character.setFirstPassive(loadout.firstPassive());
        character.setSecondPassive(loadout.secondPassive());
        character.setFreeSlot(loadout.freeSlot());
    }

    private GameCharacter lockCharacter(UUID playerPublicId, UUID characterPublicId) {
        return characterRepository.findForUpdate(characterPublicId, playerPublicId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Character not found or access denied: " + characterPublicId));
    }

    /** Runs the change and raises the version, and publishes the levels when a weapon level moved or appeared. */
    private void changeProgress(UUID playerPublicId, GameCharacter character, Runnable change) {
        SortedMap<String, Integer> weaponLevelsBefore = character.getWeaponLevels();
        change.run();
        character.raiseProgressVersion();
        // The character level follows the weapon levels, so an unchanged map means an unchanged character level.
        SortedMap<String, Integer> weaponLevels = character.getWeaponLevels();
        if (!weaponLevels.equals(weaponLevelsBefore)) {
            outboxService.append(
                    CharacterLevelsChangedPayload.EVENT_TYPE,
                    CharacterLevelsChangedPayload.EVENT_VERSION,
                    character.getPublicId(),
                    new CharacterLevelsChangedPayload(character.getPublicId(), playerPublicId, weaponLevels,
                            character.getCharacterLevel(), character.getProgressVersion()));
        }
    }

    private void refuseBrokenReport(ProgressReportedPayload report) {
        Set<ConstraintViolation<ProgressReportedPayload>> violations = validator.validate(report);
        if (!violations.isEmpty()) {
            throw new AmqpRejectAndDontRequeueException("Broken progress report: " + violations);
        }
        repeatedRow(report.gains()).ifPresent(row -> {
            throw new AmqpRejectAndDontRequeueException(row + " is listed twice");
        });
    }

    private static void refuseRepeatedRows(List<ProgressEntry> rows) {
        repeatedRow(rows).ifPresent(row -> {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, row + " is listed twice");
        });
    }

    /** The first kind and code listed a second time, as "KIND CODE". */
    private static Optional<String> repeatedRow(List<ProgressEntry> rows) {
        Set<String> seen = new HashSet<>();
        return rows.stream()
                .map(row -> row.kind() + " " + row.code())
                .filter(row -> !seen.add(row))
                .findFirst();
    }
}
