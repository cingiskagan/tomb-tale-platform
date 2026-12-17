package com.tombtale.serviceplayer.repository;

import com.tombtale.serviceplayer.entity.GameCharacter;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * JPA repository for GameCharacter entities.
 */
@Repository
public interface CharacterRepository extends JpaRepository<GameCharacter, Long> {

    List<GameCharacter> findByPlayerId(Long playerId);

    Optional<GameCharacter> findByPublicId(UUID publicId);

    /**
     * The player's character, locked until the transaction ends, so a second write for it waits.
     * Every write to a character's progress calls this first: Hibernate writes a dirty row whole.
     *
     * @param publicId       the character's {@code publicId}
     * @param playerPublicId its player's {@code publicId}
     * @return the locked row, or empty when the player has no such character
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from GameCharacter c where c.publicId = :publicId and c.player.publicId = :playerPublicId")
    Optional<GameCharacter> findForUpdate(@Param("publicId") UUID publicId, @Param("playerPublicId") UUID playerPublicId);
}
