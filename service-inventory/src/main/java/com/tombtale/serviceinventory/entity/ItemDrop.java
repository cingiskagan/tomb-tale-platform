package com.tombtale.serviceinventory.entity;

import com.tombtale.commons.entity.BaseEntity;
import com.tombtale.serviceinventory.domain.Rarity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.util.UUID;

/**
 * An item a character grabbed from the ground. A repeated drop finds it, also after the item was sold, so the item
 * is made once. Its {@code publicId} is the {@code eventId}, the same each time the answer goes out.
 */
@Entity
@Table(name = "item_drops")
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
public class ItemDrop extends BaseEntity {

    private static final int ITEM_CODE_MAX_LENGTH = 100;
    private static final int RARITY_MAX_LENGTH = 10;

    /** The id the game server made for the drop. */
    @Column(name = "drop_id", nullable = false, unique = true, updatable = false)
    private UUID dropId;

    /** The character that grabbed it. */
    @Column(name = "character_id", nullable = false, updatable = false)
    private UUID characterId;

    /** The {@code publicId} of the item it became. */
    @Column(name = "item_id", nullable = false, updatable = false)
    private UUID itemId;

    /** The item's template. */
    @Column(name = "item_code", nullable = false, updatable = false, length = ITEM_CODE_MAX_LENGTH)
    private String itemCode;

    /** The item's rarity. */
    @Enumerated(EnumType.STRING)
    @Column(name = "rarity", nullable = false, updatable = false, length = RARITY_MAX_LENGTH)
    private Rarity rarity;
}
