package com.tombtale.serviceplayer.repository;

import com.tombtale.serviceplayer.entity.GameCharacter;
import com.tombtale.serviceplayer.entity.ProgressSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/**
 * JPA repository for a character's game sessions. Read only under the character's lock.
 */
@Repository
public interface ProgressSessionRepository extends JpaRepository<ProgressSession, Long> {

    Optional<ProgressSession> findByCharacterAndSessionId(GameCharacter character, UUID sessionId);
}
