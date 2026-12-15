package com.tombtale.serviceplayer.service;

import com.tombtale.commons.outbox.OutboxService;
import com.tombtale.serviceplayer.dto.CharacterDetailResponse;
import com.tombtale.serviceplayer.dto.Loadout;
import com.tombtale.serviceplayer.dto.ProgressEntry;
import com.tombtale.serviceplayer.dto.ProgressReportRequest;
import com.tombtale.serviceplayer.dto.UpdateCharacterStatsRequest;
import com.tombtale.serviceplayer.dto.event.CharacterLevelsChangedPayload;
import com.tombtale.serviceplayer.entity.GameCharacter;
import com.tombtale.serviceplayer.entity.Player;
import com.tombtale.serviceplayer.mapper.CharacterMapper;
import com.tombtale.serviceplayer.repository.CharacterRepository;
import com.tombtale.serviceplayer.repository.PlayerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.List;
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
        applyRows(playerPublicId, character, request.progress());
        return characterMapper.toDetailResponse(character);
    }

    /**
     * Applies the game server's report when its number is higher than the last one applied; otherwise changes nothing.
     *
     * @param playerPublicId    the public ID of the player who owns the character
     * @param characterPublicId the public ID of the character
     * @param request           the report's number and totals
     * @throws ResponseStatusException 400 if a kind and code repeat, 404 if the player has no such character
     */
    @Transactional
    public void applyProgressReport(UUID playerPublicId, UUID characterPublicId, ProgressReportRequest request) {
        refuseRepeatedRows(request.progress());
        GameCharacter character = lockCharacter(playerPublicId, characterPublicId);
        if (!character.acceptReport(request.reportNumber())) {
            log.info("Ignoring report {} for character {}: {} is already applied",
                    request.reportNumber(), characterPublicId, character.getLastReportNumber());
            return;
        }
        applyRows(playerPublicId, character, request.progress());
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

    /** Sets the rows and raises the version, and publishes the levels when a weapon level moved or appeared. */
    private void applyRows(UUID playerPublicId, GameCharacter character, List<ProgressEntry> rows) {
        SortedMap<String, Integer> weaponLevelsBefore = character.getWeaponLevels();
        for (ProgressEntry row : rows) {
            character.setProgress(row.kind(), row.code(), row.experiencePoints(), row.level());
        }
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

    private static void refuseRepeatedRows(List<ProgressEntry> rows) {
        Set<String> seen = new HashSet<>();
        for (ProgressEntry row : rows) {
            if (!seen.add(row.kind() + ":" + row.code())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, row.kind() + " " + row.code() + " is listed twice");
            }
        }
    }
}
