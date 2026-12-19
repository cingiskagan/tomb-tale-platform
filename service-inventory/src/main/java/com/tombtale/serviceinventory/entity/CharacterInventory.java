package com.tombtale.serviceinventory.entity;

import com.tombtale.commons.entity.BaseEntity;
import com.tombtale.serviceinventory.domain.WeaponType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A character as inventory knows it: its owner, its coins and its dungeon lock. Its {@code publicId} is the
 * character's own, from {@code player.created}, so a character has one id on the whole platform.
 */
@Entity
@Table(name = "character_inventories")
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
public class CharacterInventory extends BaseEntity {

    /** The owner's {@code publicId}. There is no foreign key, because players live in service-player (ADR 0014). */
    @Column(name = "player_id", nullable = false, updatable = false)
    private UUID playerId;

    /** The character's coins. The schema refuses fewer than zero. */
    @Column(name = "coins", nullable = false)
    private Long coins;

    /** The run whose dungeon lock the character holds, or null with no lock. */
    @Column(name = "dungeon_run_id")
    private UUID dungeonRunId;

    /** When the dungeon lock ends unless the game server renews it, from inventory's clock. */
    @Column(name = "dungeon_lock_until")
    private Instant dungeonLockUntil;

    /** The level of each weapon type by service-player's code. A missing code means level 1. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "weapon_levels", nullable = false)
    @Builder.Default
    @SuppressWarnings("PMD.UseConcurrentHashMap") // Guarded by the character's row lock, not shared.
    private Map<String, Integer> weaponLevels = new HashMap<>();

    /** The character's level, from service-player. */
    @Column(name = "character_level", nullable = false)
    @Builder.Default
    private int characterLevel = 1;

    /** The version of the last levels event applied. It is not the {@code version} below, which guards coins. */
    @Column(name = "levels_version", nullable = false)
    private long levelsVersion;

    /** Of two coin changes made from the same read, the later commit fails. */
    @Version
    @Column(name = "version", nullable = false)
    private Integer version;

    /**
     * @param now the moment to ask about
     * @return whether the dungeon lock still holds then, which keeps the character away from dealers
     */
    public boolean inDungeonAt(Instant now) {
        return dungeonLockUntil != null && now.isBefore(dungeonLockUntil);
    }

    /**
     * @param weaponType the weapon type to ask about
     * @return the character's level in it, or 1 if service-player sent none
     */
    public int levelOf(WeaponType weaponType) {
        return weaponLevels.getOrDefault(weaponType.name(), 1);
    }

    /**
     * Takes the levels only if the version is newer than the copy's, so a late or repeated event changes nothing.
     *
     * @param newVersion        the event's version
     * @param newWeaponLevels   the event's weapon levels by code
     * @param newCharacterLevel the event's character level
     */
    public void applyLevels(long newVersion, Map<String, Integer> newWeaponLevels, int newCharacterLevel) {
        if (newVersion > levelsVersion) {
            weaponLevels = new HashMap<>(newWeaponLevels);
            characterLevel = newCharacterLevel;
            levelsVersion = newVersion;
        }
    }
}
