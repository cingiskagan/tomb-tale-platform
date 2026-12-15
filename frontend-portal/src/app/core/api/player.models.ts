export interface GameCharacter {
    publicId: string;
    name: string;
    characterLevel: number;
    createdAt: string;
}

export enum ProgressKind {
    WEAPON_TYPE = 'WEAPON_TYPE',
    SKILL = 'SKILL',
    PASSIVE = 'PASSIVE',
}

export interface ProgressEntry {
    kind: ProgressKind;
    code: string;
    experiencePoints: number;
    level: number;
}

export interface Loadout {
    firstPassive: string | null;
    secondPassive: string | null;
    freeSlot: string | null;
}

export interface CharacterDetail extends GameCharacter {
    progress: ProgressEntry[];
    lastReportNumber: number;
    loadout: Loadout;
}

export interface Player {
    publicId: string;
    displayName: string;
    profileIcon: string;
    characters: GameCharacter[];
    createdAt: string;
}

export interface PlayerFilterRequest {
    displayName?: string;
}

export interface UpdateMyProfileRequest {
    displayName: string;
    profileIcon?: string;
}

export interface UpdateCharacterStatsRequest {
    progress: ProgressEntry[];
}
