package com.tombtale.serviceplayer.entity;

import com.tombtale.commons.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.ColumnDefault;

import jakarta.persistence.CascadeType;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToMany;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Core Player entity stored in PostgreSQL.
 * <p>
 * The {@code publicId} it inherits from {@link BaseEntity} is the token's
 * {@code public_id} claim, a UUID Keycloak made for this user (ADR 0024).
 * Every service refers to a player by it.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@Entity
@Table(name = "players")
@ToString(exclude = "characters")
public class Player extends BaseEntity {

    private static final Comparator<GameCharacter> OLDEST_FIRST =
            Comparator.comparing(GameCharacter::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()));

    /** The identity provider's user id, the token's {@code sub}. It never leaves this service (ADR 0014). */
    @Column(nullable = false, unique = true)
    private String iamId;

    /** In-game display name chosen by the player. */
    @Column(nullable = false, unique = true)
    private String displayName;

    /** Selected profile icon key (e.g., pi-user) */
    @Column(nullable = false)
    @ColumnDefault("'pi-user'")
    @Builder.Default
    private String profileIcon = "pi-user";

    /**
     * Characters owned by this player.
     *
     * <p>Fetched lazily. Every read path that needs the characters says so:
     * {@code PlayerRepository.findByPublicIdWithCharacters} for the single
     * player, and the second query in {@code PlayerQueryRepositoryImpl} for a
     * page of them. An EAGER mapping here fetched them for every query whether
     * they were wanted or not, one extra select per player.
     *
     * <p>A Set, as each character's progress is: a list fetched beside a nested
     * collection repeats each character once per progress row.
     */
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    @OneToMany(mappedBy = "player", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    private Set<GameCharacter> characters = new HashSet<>();

    /**
     * The characters, oldest first, in a list no caller can change.
     * @return unmodifiable list of characters
     */
    public List<GameCharacter> getCharacters() {
        return characters.stream().sorted(OLDEST_FIRST).toList();
    }

    /**
     * Adds a character to this player.
     * @param character the character to add
     */
    public void addCharacter(GameCharacter character) {
        characters.add(character);
        character.setPlayer(this);
    }

    /**
     * Removes a character from this player.
     * @param character the character to remove
     */
    public void removeCharacter(GameCharacter character) {
        characters.remove(character);
        character.setPlayer(null);
    }
}
