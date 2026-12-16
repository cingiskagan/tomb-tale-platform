package com.tombtale.serviceplayer.entity;

import com.tombtale.serviceplayer.domain.ProgressKind;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GameCharacterTest {

    private static final String STAFF = "STAFF";
    private static final int THREE = 3;
    private static final int FIVE = 5;
    private static final int NINE = 9;
    private static final long SOME_XP = 120L;
    private static final long MORE_XP = 450L;

    /** A character with no rows is at the first level. */
    @Test
    void aCharacterWithNoRowsIsAtTheFirstLevel() {
        assertThat(new GameCharacter().getCharacterLevel()).isEqualTo(CharacterProgress.FIRST_LEVEL);
    }

    /** The highest weapon type level is the character level. */
    @Test
    void theHighestWeaponTypeLevelWins() {
        GameCharacter character = new GameCharacter();
        character.setProgress(ProgressKind.WEAPON_TYPE, STAFF, SOME_XP, THREE);
        character.setProgress(ProgressKind.WEAPON_TYPE, "ONE_HANDED_MELEE", MORE_XP, FIVE);

        assertThat(character.getCharacterLevel()).isEqualTo(FIVE);
    }

    /** Skills and passives never raise the character level, however high they are. */
    @Test
    void skillsAndPassivesDoNotCount() {
        GameCharacter character = new GameCharacter();
        character.setProgress(ProgressKind.SKILL, "HEAL", SOME_XP, NINE);
        character.setProgress(ProgressKind.PASSIVE, "IRON_BODY", SOME_XP, NINE);

        assertThat(character.getCharacterLevel()).isEqualTo(CharacterProgress.FIRST_LEVEL);

        character.setProgress(ProgressKind.WEAPON_TYPE, STAFF, SOME_XP, THREE);
        assertThat(character.getCharacterLevel()).isEqualTo(THREE);
    }

    /** Setting a kind and code again changes its row instead of adding a second one. */
    @Test
    void settingAKindAndCodeAgainUpdatesItsRow() {
        GameCharacter character = new GameCharacter();
        character.setProgress(ProgressKind.WEAPON_TYPE, STAFF, SOME_XP, THREE);
        character.setProgress(ProgressKind.WEAPON_TYPE, STAFF, MORE_XP, FIVE);

        assertThat(character.getProgress()).singleElement().satisfies(row -> {
            assertThat(row.getExperiencePoints()).isEqualTo(MORE_XP);
            assertThat(row.getLevel()).isEqualTo(FIVE);
            assertThat(row.getCharacter()).isSameAs(character);
        });
    }

    /** One code under two kinds is two rows, and the rows come back by kind and then code. */
    @Test
    void rowsAreKeptPerKindAndListedByKindThenCode() {
        GameCharacter character = new GameCharacter();
        character.setProgress(ProgressKind.PASSIVE, STAFF, SOME_XP, THREE);
        character.setProgress(ProgressKind.WEAPON_TYPE, STAFF, SOME_XP, THREE);
        character.setProgress(ProgressKind.WEAPON_TYPE, "AXE", SOME_XP, THREE);

        assertThat(character.getProgress())
                .extracting(row -> row.getKind() + ":" + row.getCode())
                .containsExactly("WEAPON_TYPE:AXE", "WEAPON_TYPE:STAFF", "PASSIVE:STAFF");
    }

    /** Added progress adds its XP to the row's and keeps the higher level, creating a missing row. */
    @Test
    void addedProgressAddsTheXpAndKeepsTheHigherLevel() {
        GameCharacter character = new GameCharacter();
        character.addProgress(ProgressKind.WEAPON_TYPE, STAFF, SOME_XP, FIVE);
        character.addProgress(ProgressKind.WEAPON_TYPE, STAFF, MORE_XP, THREE);

        assertThat(character.getProgress()).singleElement().satisfies(row -> {
            assertThat(row.getExperiencePoints()).isEqualTo(SOME_XP + MORE_XP);
            assertThat(row.getLevel()).isEqualTo(FIVE);
        });
    }
}
