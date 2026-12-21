import { ItemType, Stats, WeaponType } from './item-catalog.models';
import { BonusLine, OwnedSet, Rarity } from './inventory.models';

/** An NPC that sells the items on its stand. It is retired, never deleted. */
export interface DealerResponse {
  publicId: string;
  /** Stable, such as `TOWN_BLACKSMITH`. A stand is found by it (ADR 0032). */
  code: string;
  name: string;
  retired: boolean;
  version: number;
  createdAt: string;
  updatedAt: string;
}

export interface CreateDealerRequest {
  code: string;
  name: string;
}

/** The code never changes, and `version` is the one the edit started from. */
export interface UpdateDealerRequest {
  name: string;
  version: number;
}

/** One item a dealer sells. It never sells out. */
export interface StandEntry {
  publicId: string;
  code: string;
  name: string;
  itemType: ItemType;
  /** Its set, one of the stand's `sets`, or null. */
  setCode: string | null;
  /** Null for anything but a weapon. */
  weaponType: WeaponType | null;
  /** The level it takes to equip. */
  minLevel: number;
  /** A path on the API's origin, or null for a generic icon. */
  iconUrl: string | null;
  baseStats: Stats;
  rarity: Rarity;
  /** The bonus every copy of a custom entry carries, or null when each copy rolls its own. */
  bonus: BonusLine[] | null;
  /** The template's price times the rarity's multiplier. */
  price: number;
}

/** A dealer's stand. A retired dealer's has no entries. */
export interface Stand {
  code: string;
  name: string;
  entries: StandEntry[];
  /** Every set the entries belong to. */
  sets: Omit<OwnedSet, 'wornPieces'>[];
}

/** One line of a custom entry's bonus. Inventory works out its value from the quality. */
export type BonusLineRequest = Pick<BonusLine, 'stat' | 'quality'>;

/** A bonus makes it a custom entry, which inventory refuses while custom stand items are off. */
export interface StandEntryRequest {
  templateId: string;
  rarity: Rarity;
  bonus?: BonusLineRequest[];
}

/** The settings inventory runs with, so the portal hides what inventory would refuse. */
export interface InventorySettings {
  customStandItemsEnabled: boolean;
}
