package com.tombtale.serviceplayer.entity;

import com.tombtale.commons.entity.BaseEntity;
import com.tombtale.serviceplayer.domain.ProgressKind;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * A playable character owned by a {@link Player}, with its progress per weapon type, skill and passive.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@Entity
@Table(name = "characters")
@ToString(exclude = {"player", "progress"})
public class GameCharacter extends BaseEntity {

    private static final int CODE_LENGTH = 64;

    private static final Comparator<CharacterProgress> BY_KIND_AND_CODE =
            Comparator.comparing(CharacterProgress::getKind).thenComparing(CharacterProgress::getCode);

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "player_id", nullable = false)
    private Player player;

    @Column(nullable = false)
    private String name;

    /** Rises at every applied report and admin edit, so a consumer of its levels can drop an older event. */
    @Setter(AccessLevel.NONE)
    @Column(nullable = false)
    private long progressVersion;

    /** The first passive slot's code, or null when empty. */
    @Column(length = CODE_LENGTH)
    private String firstPassive;

    /** The second passive slot's code, or null when empty; never the first's. */
    @Column(length = CODE_LENGTH)
    private String secondPassive;

    /** The free slot's code, or null when empty. */
    @Column(length = CODE_LENGTH)
    private String freeSlot;

    /** A Set, so one query can fetch it with the player's characters, which are a Set too. */
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    @OneToMany(mappedBy = "character", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    private Set<CharacterProgress> progress = new HashSet<>();

    /** The rows, by kind and then code. */
    public List<CharacterProgress> getProgress() {
        return progress.stream().sorted(BY_KIND_AND_CODE).toList();
    }

    /** The highest weapon type level, or the first level with none. */
    public int getCharacterLevel() {
        return progress.stream()
                .filter(row -> row.getKind() == ProgressKind.WEAPON_TYPE)
                .mapToInt(CharacterProgress::getLevel)
                .max()
                .orElse(CharacterProgress.FIRST_LEVEL);
    }

    /** Each weapon type with a row, by code, to its level. */
    public SortedMap<String, Integer> getWeaponLevels() {
        SortedMap<String, Integer> levels = new TreeMap<>();
        progress.stream()
                .filter(row -> row.getKind() == ProgressKind.WEAPON_TYPE)
                .forEach(row -> levels.put(row.getCode(), row.getLevel()));
        return levels;
    }

    /** Counts one more change of the progress. */
    public void raiseProgressVersion() {
        progressVersion++;
    }

    /** Sets one kind and code's XP and level, adding its row when there is none. */
    public void setProgress(ProgressKind kind, String code, long experiencePoints, int level) {
        CharacterProgress row = findOrAddRow(kind, code);
        row.setExperiencePoints(experiencePoints);
        row.setLevel(level);
    }

    /** Adds XP to one kind and code and keeps the higher of the two levels, adding its row when there is none. */
    public void addProgress(ProgressKind kind, String code, long experiencePoints, int level) {
        CharacterProgress row = findOrAddRow(kind, code);
        row.setExperiencePoints(row.getExperiencePoints() + experiencePoints);
        row.setLevel(Math.max(row.getLevel(), level));
    }

    private CharacterProgress findOrAddRow(ProgressKind kind, String code) {
        return progress.stream()
                .filter(existing -> existing.getKind() == kind && existing.getCode().equals(code))
                .findFirst()
                .orElseGet(() -> addRow(kind, code));
    }

    private CharacterProgress addRow(ProgressKind kind, String code) {
        CharacterProgress row = CharacterProgress.builder().character(this).kind(kind).code(code).build();
        progress.add(row);
        return row;
    }
}
