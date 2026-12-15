package com.tombtale.serviceplayer.controller;

import com.tombtale.commons.security.RoleConstants;
import com.tombtale.serviceplayer.dto.CharacterDetailResponse;
import com.tombtale.serviceplayer.dto.Loadout;
import com.tombtale.serviceplayer.dto.ProgressReportRequest;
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
import org.springframework.web.bind.annotation.PutMapping;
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

    /** GET: the player's characters with every progress row, for the game server, admins and game masters. */
    @PreAuthorize(RoleConstants.IS_GAME_SERVER + " or " + RoleConstants.IS_ADMIN_OR_GAME_MASTER)
    @GetMapping
    public ResponseEntity<List<CharacterDetailResponse>> listCharacters(@PathVariable UUID publicId) {
        return ResponseEntity.ok(characterService.listCharacters(publicId));
    }

    /**
     * PATCH /api/v1/players/{publicId}/characters/{characterPublicId}/stats
     * <p>
     * Sets the listed XP and levels by kind and code, for tests. Restricted to admin/game master roles.
     *
     * @param publicId           player public ID (used for routing context and ownership validation)
     * @param characterPublicId  character public ID
     * @param request            the rows to set
     * @return the character with every progress row
     */
    @PreAuthorize(RoleConstants.IS_ADMIN_OR_GAME_MASTER)
    @PatchMapping("/{characterPublicId}/stats")
    public ResponseEntity<CharacterDetailResponse> updateCharacterStats(
            @PathVariable UUID publicId,
            @PathVariable UUID characterPublicId,
            @Valid @RequestBody UpdateCharacterStatsRequest request) {
        log.info("Admin setting {} progress rows for character: {} (Player: {})",
                request.progress().size(), characterPublicId, publicId);
        return ResponseEntity.ok(characterService.updateCharacterStats(publicId, characterPublicId, request));
    }

    /**
     * PUT /api/v1/players/{publicId}/characters/{characterPublicId}/progress
     * <p>
     * The game server's report of the character's totals. 204 whether it applied or was older than the last one.
     *
     * @param publicId          player public ID
     * @param characterPublicId character public ID
     * @param request           the report's number and totals
     * @return 204 No Content
     */
    @PreAuthorize(RoleConstants.IS_GAME_SERVER)
    @PutMapping("/{characterPublicId}/progress")
    public ResponseEntity<Void> reportProgress(
            @PathVariable UUID publicId,
            @PathVariable UUID characterPublicId,
            @Valid @RequestBody ProgressReportRequest request) {
        characterService.applyProgressReport(publicId, characterPublicId, request);
        return ResponseEntity.noContent().build();
    }

    /**
     * PUT /api/v1/players/{publicId}/characters/{characterPublicId}/loadout
     * <p>
     * The game server's save of the character's slots; all three are replaced, a null clearing one.
     *
     * @param publicId          player public ID
     * @param characterPublicId character public ID
     * @param loadout           the three slots
     * @return 204 No Content
     */
    @PreAuthorize(RoleConstants.IS_GAME_SERVER)
    @PutMapping("/{characterPublicId}/loadout")
    public ResponseEntity<Void> saveLoadout(
            @PathVariable UUID publicId,
            @PathVariable UUID characterPublicId,
            @Valid @RequestBody Loadout loadout) {
        characterService.saveLoadout(publicId, characterPublicId, loadout);
        return ResponseEntity.noContent().build();
    }
}
