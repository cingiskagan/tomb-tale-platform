package com.tombtale.serviceplayer.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import com.tombtale.serviceplayer.entity.Player;

import java.util.Optional;
import java.util.UUID;

/**
 * JPA repository for Player entities.
 */
@Repository
public interface PlayerRepository
        extends JpaRepository<Player, Long>, PlayerQueryRepository {

    /**
     * Find a player by public ID with their characters and each one's progress already loaded.
     *
     * <p>The {@code /me} endpoint maps characters into its response, and it
     * runs outside a transaction, so the collections have to arrive with the
     * player. Both are Sets, so the join repeats no character.
     *
     * @param publicId the {@code public_id} claim of the caller's token
     * @return the player with its characters and their progress initialised, if one exists
     */
    @Query("select p from Player p left join fetch p.characters c left join fetch c.progress where p.publicId = :publicId")
    Optional<Player> findByPublicIdWithCharacters(UUID publicId);

    /** Find a player by their in-game display name. */
    Optional<Player> findByDisplayName(String displayName);

    /** Find a player by public ID. */
    Optional<Player> findByPublicId(UUID publicId);

    /** Check if a display name is already taken (case-insensitive). */
    boolean existsByDisplayNameIgnoreCase(String displayName);
}
