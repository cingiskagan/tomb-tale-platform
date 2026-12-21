package com.tombtale.serviceinventory.repository;

import com.tombtale.serviceinventory.entity.ItemDrop;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * Reads and writes the items characters grabbed.
 */
public interface ItemDropRepository extends JpaRepository<ItemDrop, Long> {

    /**
     * @param dropId the id the game server made for the drop
     * @return the saved drop, or empty for one inventory has not seen
     */
    Optional<ItemDrop> findByDropId(UUID dropId);
}
