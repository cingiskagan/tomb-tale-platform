/** What kind of item a template is. Mirrors `ItemType` in service-inventory. */
export enum ItemType {
  ONE_HANDED_WEAPON = 'ONE_HANDED_WEAPON',
  TWO_HANDED_WEAPON = 'TWO_HANDED_WEAPON',
  SHIELD = 'SHIELD',
  HELMET = 'HELMET',
  ARMOR = 'ARMOR',
  GLOVES = 'GLOVES',
  BOOTS = 'BOOTS',
  AMULET = 'AMULET',
  RING = 'RING',
}

/** Jewelry has no base stats, so inventory never takes it at gray. */
export function isJewelry(itemType: ItemType): boolean {
  return itemType === ItemType.AMULET || itemType === ItemType.RING;
}

/** The kind of weapon a character levels. Mirrors `WeaponType` in service-inventory. */
export enum WeaponType {
  ONE_HANDED_MELEE = 'ONE_HANDED_MELEE',
  STAFF = 'STAFF',
}

/** The weapon type a template of the item type has, or null if it is no weapon. */
export function weaponTypeFor(itemType: ItemType | null): WeaponType | null {
  if (itemType === ItemType.ONE_HANDED_WEAPON) return WeaponType.ONE_HANDED_MELEE;
  return itemType === ItemType.TWO_HANDED_WEAPON ? WeaponType.STAFF : null;
}

/** The seven stats an item can carry. Mirrors `Stat` in service-inventory, which refuses any other name. */
export const STATS = [
  'DAMAGE',
  'CRIT_CHANCE',
  'CRIT_DAMAGE',
  'ARMOR',
  'MAX_HP',
  'MAX_STAMINA',
  'STAMINA_REGENERATION',
] as const;

export type Stat = (typeof STATS)[number];

/** Stat names with their values, as base stats or a set's bonus. */
export type Stats = Partial<Record<Stat, number>>;

/** What a line of a stat is worth at quality 0 and 1, before rounding. */
export interface BonusRange {
  min: number;
  max: number;
}

/** What a quality gives: rounded with halves up, and at least 1. Mirrors `GameRules.Range.valueAt`. */
export function lineValue({ min, max }: BonusRange, quality: number): number {
  const exact = min + quality * (max - min);
  // A value has at most six decimals, so this only drops the float error that would round a half down.
  return Math.max(1, Math.round(Number(exact.toFixed(6))));
}

/** Each item type's rolled stats with their ranges at one item level. A stat missing from a type never rolls on it. */
export type BonusRanges = Partial<Record<ItemType, Partial<Record<Stat, BonusRange>>>>;

export interface ItemTemplateResponse {
  publicId: string;
  code: string;
  name: string;
  itemType: ItemType;
  weaponType: WeaponType | null;
  /** The level it takes to equip, also the item level. */
  minLevel: number;
  maxStackSize: number;
  price: number;
  baseStats: Stats;
  assetKey: string;
  iconHash: string | null;
  itemSetId: string | null;
  retired: boolean;
  version: number;
  createdAt: string;
  updatedAt: string;
}

export interface CreateItemTemplateRequest {
  code: string;
  name: string;
  itemType: ItemType;
  weaponType: WeaponType | null;
  minLevel: number;
  price: number;
  baseStats: Stats;
  assetKey: string;
  iconHash: string | null;
  itemSetId: string | null;
}

/** The code, the type and the weapon type never change, and `version` is the one the edit started from. */
export interface UpdateItemTemplateRequest {
  name: string;
  minLevel: number;
  price: number;
  baseStats: Stats;
  assetKey: string;
  iconHash: string | null;
  itemSetId: string | null;
  version: number;
}

/** A set with the bonus each of 2, 3 and 4 worn pieces adds on top. */
export interface ItemSetResponse {
  publicId: string;
  code: string;
  name: string;
  twoPieceBonus: Stats;
  threePieceBonus: Stats;
  fourPieceBonus: Stats;
  version: number;
  createdAt: string;
  updatedAt: string;
}

export interface CreateItemSetRequest {
  code: string;
  name: string;
  twoPieceBonus: Stats;
  threePieceBonus: Stats;
  fourPieceBonus: Stats;
}

export interface UpdateItemSetRequest {
  name: string;
  twoPieceBonus: Stats;
  threePieceBonus: Stats;
  fourPieceBonus: Stats;
  version: number;
}

export interface ItemIconResponse {
  hash: string;
  contentType: string;
}
