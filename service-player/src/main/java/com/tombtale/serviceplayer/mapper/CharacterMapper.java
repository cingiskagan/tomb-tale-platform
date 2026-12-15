package com.tombtale.serviceplayer.mapper;

import com.tombtale.serviceplayer.dto.CharacterDetailResponse;
import com.tombtale.serviceplayer.dto.CharacterResponse;
import com.tombtale.serviceplayer.dto.ProgressEntry;
import com.tombtale.serviceplayer.entity.CharacterProgress;
import com.tombtale.serviceplayer.entity.GameCharacter;
import org.mapstruct.Mapper;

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
    CharacterDetailResponse toDetailResponse(GameCharacter character);

    /**
     * @param row one progress row
     * @return its kind, code, XP and level
     */
    ProgressEntry toEntry(CharacterProgress row);
}
