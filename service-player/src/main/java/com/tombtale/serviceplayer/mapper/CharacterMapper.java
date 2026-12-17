package com.tombtale.serviceplayer.mapper;

import com.tombtale.serviceplayer.dto.CharacterDetailResponse;
import com.tombtale.serviceplayer.dto.CharacterResponse;
import com.tombtale.serviceplayer.dto.Loadout;
import com.tombtale.serviceplayer.dto.ProgressEntry;
import com.tombtale.serviceplayer.entity.CharacterProgress;
import com.tombtale.serviceplayer.entity.GameCharacter;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * MapStruct mapper from a {@link GameCharacter} and its progress to their DTOs.
 */
@Mapper(componentModel = "spring")
public interface CharacterMapper {

    /**
     * @param character the character, its progress loaded
     * @return the character as a profile lists it
     */
    CharacterResponse toResponse(GameCharacter character);

    /**
     * @param character the character, its progress loaded
     * @return the character with every progress row
     */
    @Mapping(target = "loadout", source = "character")
    CharacterDetailResponse toDetailResponse(GameCharacter character);

    /**
     * @param character the character
     * @return its three slots
     */
    default Loadout toLoadout(GameCharacter character) {
        return new Loadout(character.getFirstPassive(), character.getSecondPassive(), character.getFreeSlot());
    }

    /**
     * @param row one progress row
     * @return its kind, code, XP and level
     */
    ProgressEntry toEntry(CharacterProgress row);
}
