package com.tombtale.serviceplayer.controller;

import com.tombtale.commons.security.RoleConstants;
import com.tombtale.serviceplayer.dto.CharacterResponse;
import com.tombtale.serviceplayer.dto.UpdateCharacterStatsRequest;
import com.tombtale.serviceplayer.service.CharacterService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * REST controller for character operations.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/players/{publicId}/characters")
@RequiredArgsConstructor
public class CharacterController {

    private final CharacterService characterService;

    /** GET: the player's characters, for the game server alone. It reads the names a town shows. */
    @PreAuthorize(RoleConstants.IS_GAME_SERVER)
    @GetMapping
    public ResponseEntity<List<CharacterResponse>> listCharacters(@PathVariable UUID publicId) {
        return ResponseEntity.ok(characterService.listCharacters(publicId));
    }

    /**
     * PATCH /api/v1/players/{publicId}/characters/{characterPublicId}/stats
     * <p>
     * Updates the core progression stats of a character.
     * Restricted to admin/game master roles.
     *
     * @param publicId           player public ID (used for routing context and ownership validation)
     * @param characterPublicId  character public ID
     * @param request            the new stats
     * @return the updated character
     */
    @PreAuthorize(RoleConstants.IS_ADMIN_OR_GAME_MASTER)
    @PatchMapping("/{characterPublicId}/stats")
    public ResponseEntity<CharacterResponse> updateCharacterStats(
            @PathVariable UUID publicId,
            @PathVariable UUID characterPublicId,
            @Valid @RequestBody UpdateCharacterStatsRequest request) {
        log.info("Admin updating stats for character: {} (Player: {}), new level: {}, new XP: {}",
                characterPublicId, publicId, request.getLevel(), request.getExperiencePoints());
        CharacterResponse updated = characterService.updateCharacterStats(publicId, characterPublicId, request);
        return ResponseEntity.ok(updated);
    }
}
