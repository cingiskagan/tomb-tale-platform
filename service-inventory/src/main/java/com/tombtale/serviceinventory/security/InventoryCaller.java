package com.tombtale.serviceinventory.security;

import com.tombtale.commons.security.PublicIdClaim;
import com.tombtale.commons.security.RoleConstants;
import com.tombtale.serviceinventory.entity.CharacterInventory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.UUID;

/**
 * Who calls for a character's inventory: {@code platform_admin} may act on any character, {@code game_server} may
 * read any, and anyone else only acts on a character they own (ADR 0031).
 *
 * @param playerId   the token's {@code public_id}, or null when it has none
 * @param admin      whether the token carries {@code platform_admin}
 * @param gameServer whether the token carries {@code game_server}
 */
public record InventoryCaller(UUID playerId, boolean admin, boolean gameServer) {

    /**
     * @param token the caller's validated token
     * @return the caller it names
     */
    public static InventoryCaller from(JwtAuthenticationToken token) {
        return new InventoryCaller(PublicIdClaim.read(token.getToken()).orElse(null),
                holds(token, RoleConstants.PLATFORM_ADMIN), holds(token, RoleConstants.GAME_SERVER));
    }

    /**
     * @param character the character the caller reads
     * @throws AccessDeniedException if the caller is not the game server and may not act on it, which answers 403
     */
    public void checkMayRead(CharacterInventory character) {
        if (!gameServer) {
            checkMayActOn(character);
        }
    }

    /**
     * @param character the character the caller asks for
     * @throws AccessDeniedException if the caller is no admin and doesn't own it, which answers 403
     */
    public void checkMayActOn(CharacterInventory character) {
        if (!admin && !character.getPlayerId().equals(playerId)) {
            throw new AccessDeniedException("The character belongs to another player");
        }
    }

    private static boolean holds(JwtAuthenticationToken token, String role) {
        return token.getAuthorities().stream().map(GrantedAuthority::getAuthority).anyMatch(role::equals);
    }
}
