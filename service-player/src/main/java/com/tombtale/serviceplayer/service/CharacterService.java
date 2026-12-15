package com.tombtale.serviceplayer.service;

import com.tombtale.serviceplayer.dto.CharacterDetailResponse;
import com.tombtale.serviceplayer.dto.ProgressEntry;
import com.tombtale.serviceplayer.dto.UpdateCharacterStatsRequest;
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
        GameCharacter character = characterRepository.findForUpdate(characterPublicId, playerPublicId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Character not found or access denied: " + characterPublicId));

        for (ProgressEntry row : request.progress()) {
            character.setProgress(row.kind(), row.code(), row.experiencePoints(), row.level());
        }
        return characterMapper.toDetailResponse(character);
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
