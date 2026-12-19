import { ItemType, Stat, Stats } from './item-catalog.models';

/** A character's nine equipment slots. Mirrors `EquipmentSlot` in service-inventory. */
export enum EquipmentSlot {
  MAIN_HAND = 'MAIN_HAND',
  OFF_HAND = 'OFF_HAND',
  HEAD = 'HEAD',
  CHEST = 'CHEST',
  HANDS = 'HANDS',
  FEET = 'FEET',
  NECK = 'NECK',
  RING_1 = 'RING_1',
  RING_2 = 'RING_2',
}

/** An item's rarity, lowest first. Mirrors `Rarity` in service-inventory. */
export enum Rarity {
  GRAY = 'GRAY',
  GREEN = 'GREEN',
  BLUE = 'BLUE',
  PURPLE = 'PURPLE',
  ORANGE = 'ORANGE',
  RED = 'RED',
}

/** How many bonus stats a copy of the rarity carries: none for gray, 5 for red. Mirrors `Rarity.bonusCount`. */
export function bonusCount(rarity: Rarity): number {
  return Object.values(Rarity).indexOf(rarity);
}

/** One roll of an item's bonus. A stat can roll more than once, and each roll is a line of its own. */
export interface BonusLine {
  stat: Stat;
  /** How good the roll is, from 0 to 1. A custom stand item's may pass 1. */
  quality: number;
  /** What the quality gives at the item's level. Inventory works it out on every read. */
  value: number;
}

/** One item or stack a character owns. It has a slot or a cell, never both. */
export interface InventoryItem {
  publicId: string;
  code: string;
  name: string;
  itemType: ItemType;
  /** A path on the API's origin, or null for a generic icon. */
  iconUrl: string | null;
  rarity: Rarity;
  bonus: BonusLine[];
  finalStats: Stats;
  quantity: number;
  /** What a dealer pays for the whole stack. */
  sellPrice: number;
  equipmentSlot: EquipmentSlot | null;
  bagPosition: number | null;
}

/** A set the character owns a piece of, with the bonus each of 2, 3 and 4 worn pieces adds on top. */
export interface OwnedSet {
  code: string;
  name: string;
  wornPieces: number;
  twoPieceBonus: Stats;
  threePieceBonus: Stats;
  fourPieceBonus: Stats;
}

/** What every inventory read and change answers with. Stats are computed at read time. */
export interface CharacterInventory {
  characterId: string;
  coins: number;
  equipment: Partial<Record<EquipmentSlot, InventoryItem>>;
  bag: InventoryItem[];
  sets: OwnedSet[];
  /** The equipped items' final stats plus every set bonus reached. */
  equipmentStats: Stats;
}
