package com.tombtale.serviceplayer.entity;

import com.tombtale.commons.entity.BaseEntity;
import com.tombtale.serviceplayer.domain.ProgressKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * A character's XP and level in one weapon type, skill or passive.
 * A code with no row is at {@link #FIRST_LEVEL} with no XP.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@Entity
@Table(name = "character_progress")
public class CharacterProgress extends BaseEntity {

    /** The level of every code a character has no row for. */
    public static final int FIRST_LEVEL = 1;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "character_id", nullable = false)
    private GameCharacter character;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProgressKind kind;

    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private long experiencePoints;

    @Column(nullable = false)
    private int level;
}
