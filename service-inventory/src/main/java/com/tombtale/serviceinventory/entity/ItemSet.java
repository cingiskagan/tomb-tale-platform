package com.tombtale.serviceinventory.entity;

import com.tombtale.commons.entity.BaseEntity;
import com.tombtale.serviceinventory.domain.Stat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A group of templates that adds a bonus at 2, 3 and 4 worn pieces, each on top of the ones below it.
 */
@Entity
@Table(name = "item_sets")
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
public class ItemSet extends BaseEntity {

    private static final int CODE_MAX_LENGTH = 100;
    private static final int NAME_MAX_LENGTH = 100;
    private static final int TWO_PIECES = 2;
    private static final int THREE_PIECES = 3;
    private static final int FOUR_PIECES = 4;

    /** A stable key such as {@code IRON_SET}, fixed at creation like a template's. */
    @Column(name = "code", nullable = false, unique = true, updatable = false, length = CODE_MAX_LENGTH)
    @Setter(AccessLevel.NONE)
    private String code;

    /** The name the portal and the game show. */
    @Column(name = "name", nullable = false, length = NAME_MAX_LENGTH)
    private String name;

    /** The stats 2 worn pieces add. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "two_piece_bonus", nullable = false)
    private Map<Stat, Integer> twoPieceBonus;

    /** The stats a third worn piece adds on top. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "three_piece_bonus", nullable = false)
    private Map<Stat, Integer> threePieceBonus;

    /** The stats a fourth worn piece adds on top. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "four_piece_bonus", nullable = false)
    private Map<Stat, Integer> fourPieceBonus;

    /** The version an edit started from must still be this one. */
    @Version
    @Column(name = "version", nullable = false)
    private Integer version;

    /**
     * @param wornPieces how many of the set's templates the character wears
     * @return every bonus those pieces reach, added up
     */
    public Map<Stat, Integer> bonusFor(long wornPieces) {
        List<Map<Stat, Integer>> reached = new ArrayList<>();
        if (wornPieces >= TWO_PIECES) {
            reached.add(twoPieceBonus);
        }
        if (wornPieces >= THREE_PIECES) {
            reached.add(threePieceBonus);
        }
        if (wornPieces >= FOUR_PIECES) {
            reached.add(fourPieceBonus);
        }
        return Stat.sum(reached);
    }
}
