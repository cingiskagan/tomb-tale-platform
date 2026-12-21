# Tomb Tale — Stat, Skill and Item System

Last updated: December 14, 2026

This document consolidates the current design decisions for the stat, skill and item systems. It also summarizes the existing inventory system and the changes it needs.

It is newer than the other design documents and wins where they differ: over the [inventory design](inventory-design.md)'s damage types, bonus stats and full-set bonus, the [GDD](milestone-1-game-design-document.md)'s damage formula and resources, and the [pathway](pathway.md)'s order of skills and levels. The inventory design still decides the rest of the item system.

## 0. Notes for the agent

- **Scope:** Sections 3–16 are the MVP scope and must be implemented. Sections 17 and 18 belong to the post-MVP phase and must not be implemented now. However, the MVP code must be written so that these sections can be added later without major rework. The MVP is Act 1 up to level 10, and the [pathway](pathway.md) builds it in its Milestone 1.
- **Numbers:** All numeric values in this document are placeholders. None of them may be hard-coded. Values are stored as data (templates, skill data, tables, coefficients) and tuned during testing.
- **Existing system:** The inventory system (`service-inventory`) already works. Section 13 lists what changes in it and in `service-player`.
- **Repos:** Each part is built in the repo that owns it (Section 15). A session changes code only in its own folder ([CLAUDE.md](../../CLAUDE.md)).
- **Uncertainty:** Do not guess on undefined topics. First check the open questions in Section 19. If the topic is not listed there, ask the developer.
- **Tests:** The example calculations in Section 16 can be used as expected values in unit tests.

## 1. Context and design principles

**Context:** An online ARPG with Diablo-style combat, low-poly art, a PvE focus and cross-platform support, including mobile. The engine is Unity and the networking layer is FishNet. The MVP covers Act 1 and ends at level 10.

**Principles:**

- There is no class system.
- There are no distributable stat or skill points.
- Anyone can become anything. The only limit is time.
- Build identity comes from what the player equips at the same time: 4 skill buttons, 2 passive slots, equipment and, after the MVP, 1 nature.
- Progression is use-based. Weapon, skill and passive levels increase through use.
- On the item side, power growth within a tier comes from rarity.
- The system starts simple and is extended step by step.

## 2. Glossary

| Term | Meaning |
|---|---|
| Raw damage | The damage of every weapon that no nature has converted. The only damage type in the MVP. It is a type, not damage before armor. |
| Template | Item definition: type, base stats, price, minimum level. |
| Instance | An item owned by a character: rarity and bonus lines. |
| Item tier | In the MVP, each item type has two tiers, and a new character's robe is tier 0. |
| Weapon type | What a weapon's level and skills belong to: one-handed melee (`ONE_HANDED_MELEE`) or staff (`STAFF`) in the MVP. The item type only says one- or two-handed. |
| Bonus line (affix) | A random stat line added based on rarity. |
| Rarity | Gray, Green, Blue, Purple, Orange, Red. |
| Character level | The highest weapon level. |
| Effective level | The level used in XP calculations. |
| Capped monster level | The monster level used in XP calculations, with an upper limit. |
| Level difference multiplier | XP multiplier based on the difference between the capped monster level and the effective level. |
| XP gain coefficient | A separate XP gain multiplier for weapons, skills, passives and Heal. |
| Power | A single value calculated from stats. It does not affect XP. |
| Free slot (R) | The 4th button of the skill bar. |
| No-staff multiplier | The penalty for a skill used in the free slot without a staff equipped. |
| Effective healing | Healing excluding overheal. |
| Shield (item) | An item equipped in the off-hand slot. |
| Nature | Post-MVP. A passive system that introduces damage types. |
| Nature affinity | The share of conversion that a weapon type receives. |
| Conversion rate | The share of raw damage that converts into nature damage. |
| Amplification | The increase applied to the converted portion. Not to be confused with item power growth. |
| Signature effect | An effect unique to each nature. Each nature has one personal effect and one group effect. |
| Signature effect affinity weight | The parameter that controls how much a signature effect's strength depends on nature affinity. |
| Weakness / resistance | Damage multipliers based on nature matchups. |
| Absorb Shield | The group effect of the Divine nature. Not to be confused with the shield item. |

## 3. Levels

- **Weapon level (1–10):** Each weapon type has its own level. It gains XP from monsters killed while that weapon is equipped.
- **Character level:** It has no XP of its own. It equals the highest weapon level and therefore never decreases. It increases base stats (Section 10.1). Armor, shield and jewelry requirements check this level.
- **Skill level (1–10):** A skill gains XP when used. Each level increases the skill's main value (damage or healing) by 5%: `1 + (skill level − 1) × 0.05`.
- **Passive level (1–10):** An equipped passive gains XP.
- **Shared XP table:** Weapons, skills and passives (and natures after the MVP) use the same level XP table. Balance is achieved through the amount of XP each category gains (Section 4).
- In the MVP, all levels cap at 10.

## 4. XP rules

```text
Effective level      = floor((Equipped weapon level + Character level) / 2)
Capped monster level = min(Monster level, Effective level + 2)
Difference           = Capped monster level − Effective level
XP gained            = Base XP(Capped monster level) × Type multiplier
                       × Level difference multiplier × XP gain coefficient
```

| Difference | Level difference multiplier |
|---|---|
| −3 or lower | 20% |
| −2 | 50% |
| −1 | 80% |
| 0 | 100% |
| +1 | 115% |
| +2 | 130% |

- **Base XP:** Comes from a table based on monster level.
- **Type multiplier:** Normal monster 1, elite monster 1.5, boss 3.
- **Monster level cap:** If a monster is more than 2 levels above the effective level, it gives XP as if it were a monster at effective level + 2. This cap mainly prevents a strong player from leveling a weak player too fast with very high-level monsters in a group.
- **No weapon:** Without a weapon, buttons 1–3 stay locked, no weapon gains XP, and the effective level is the character level.
- **XP gain coefficient:** Weapons, skills and passives each have their own coefficient. The default value is 1. For example, if skills should level more slowly, the skill coefficient is set to 0.8.
- When a monster dies, each of the following receives the XP gained separately. The XP is not split between them.
  - The equipped weapon
  - Every attack skill that hit that monster at least once (including the basic attack)
  - Every equipped passive
- Attack skills that were not used or did not hit the monster gain no XP.
- If a staff skill in the free slot is used with a one-handed melee weapon, the skill itself gains XP. The staff's weapon level does not gain XP. The weapon XP goes to the equipped weapon's type, one-handed melee.
- **Heal** does not gain XP from monster deaths. It gains XP equal to its total effective healing across all targets. Heal's XP gain coefficient: 1 HP = 1 XP. The level difference multiplier does not apply to Heal.

### 4.1 Group XP

- When a monster dies, all group members nearby (e.g., within 30 meters) gain XP.
- XP is not split between members. Each member calculates XP based on their own effective level and receives all of it.
- This rule naturally closes the gap between members. A strong player gains little XP from monsters below their level. A weak player gains more XP from monsters above their level. The monster level cap prevents this advantage from becoming excessive.
- Skill XP still goes only to skills that hit the monster. The equipped weapon and equipped passives gain XP without needing a hit.
- Heal also gains XP by healing allies in the group.

## 5. Power

Power is a single value calculated from the player's stats. **It does not affect XP.**

Uses:

- Item comparison in the UI
- A "recommended power" value for dungeons
- Tracking the power of a typical player in balance tests

```text
Attack           = Weapon damage × (1 + damage bonus)
                   × (1 + crit chance × crit damage)
                   × (1 + (average weapon skill level − 1) × 0.05)
Damage reduction = Armor / (Armor + 10 × Character level)
Durability       = Max HP / (1 − Damage reduction)
Power            = √(Attack × Durability)
```

- "Average weapon skill level" is the average level of the equipped weapon's unlocked skills.
- The damage reduction in the Power formula is calculated against a monster of the character's own level.
- Stamina stats are not included in Power in the MVP.

## 6. Unlock table

| Level | Unlocked by weapon level (separate for each weapon) | Unlocked by character level |
|---|---|---|
| 1 | Basic attack, tier 1 weapon | Tier 0 robe, tier 1 shield, amulet and ring |
| 2 | — | Ragged chest armor, passive slot 1 |
| 3 | Cone attack | Ragged boots |
| 4 | Staff only: Heal | Ragged gloves, free slot (R) |
| 5 | Focused attack | Ragged helmet (set complete) |
| 6 | Tier 2 weapon | Passive slot 2, tier 2 shield, amulet and ring |
| 7 | — | Leather chest armor |
| 8 | — | Leather boots |
| 9 | — | Leather gloves |
| 10 | — | Leather helmet (set complete), Act 1 final dungeon |

- Buttons are visible on screen from the start and stay locked until they unlock.
- A new character starts wearing only the Root Club `CLUB_WOOD` and the tier 0 robe `SMOCK_HEMP`, which inventory equips from `game-rules.starting-outfit` when it creates the character, with the [starting coins](inventory-design.md#coins) ([ADR 0046](../adr/0046-inventory-dresses-a-new-character-and-the-beginner-set-is-a-coin-gift.md)).

## 7. Item tiers and templates

In the MVP, all items consist of two tiers. Tier 1 covers levels 1–5, and tier 2 covers levels 6–10.

| Item | Tier 1 | Tier 2 |
|---|---|---|
| One-handed melee | Root Club `CLUB_WOOD`: min. level 1, base damage 8 | Curved Bronze Knife `KNIFE_BRONZE`: min. level 6, base damage 21 |
| Staff | Herder's Staff `STAFF_WOOD`: min. level 1, base damage 8 | The art makes and names it: min. level 6, base damage 21 |
| Shield | Board Shield `SHIELD_WOOD`: min. level 1, 4 armor | Bronze-Rimmed Shield `SHIELD_ROUND`: min. level 6, 8 armor |
| Amulet | Knucklebone Charm `AMULET_BONE`: min. level 1 | Copper Pendant `AMULET_COPPER`: min. level 6 |
| Ring | Horn Ring `RING_HORN`: min. level 1 | Copper Ring `RING_COPPER`: min. level 6 |
| Armor set (head, chest, hands, feet) | Ragged `RAGGED_SET`: pieces unlock at levels 2–5 | Leather `LEATHER_SET`: pieces unlock at levels 7–10 |

- Power growth within a tier comes from rarity. A Gray item has no bonus lines, and a Red item has 5 bonus lines.
- Jewelry has no base stats. Its power comes only from bonus lines.
- A one-handed melee weapon leaves the off-hand free for a shield. The staff is two-handed, and a shield cannot be equipped with it.
- Tier 0 is one worn-out robe for the chest, min. level 1, in no set. The art makes and names it.
- The art chooses the name players see for each weapon type. Two-handed melee weapons, such as the art's Crescent Axe `AXE_BRONZE`, stay hidden until their skills exist and they get a type of their own (Section 18).
- Values are placeholders. Names, codes and looks come from the art (`../tomb-tale-blender/docs/town-and-starter-items.md`), and the platform finds a template by its code.

## 8. Skills and skill bar

### 8.1 Skill bar

- The skill bar has four buttons.
- Buttons 1–3 always come from the equipped weapon.
- Button 4 (R) is the free slot.
- On mobile, four buttons are always on screen.

### 8.2 Weapon skills

| Button | Type | One-handed melee | Staff | Effect | Example value | Stamina / cooldown |
|---|---|---|---|---|---|---|
| 1 | Basic attack | Strike | Spirit Bolt | Normal attack on a single target | 100% weapon damage | — |
| 2 | Cone attack | Cleave | Spirit Wave | Hits enemies in a V-shaped area in front | 130% weapon damage | 20 stamina |
| 3 | Focused attack | Sunder | Spirit Spear | Strong attack on a single target | 250% weapon damage | 35 stamina / 6 s |

- The basic attack costs no stamina.
- One-handed melee weapons attack at close range, and the staff attacks at range.
- Staff skills have no nature of their own. In the MVP they use fire visuals, but they deal raw damage in calculations.
- Skill values are placeholders.

### 8.3 Free slot (R)

- The free slot can hold one of the staff's three skills or Heal.
- The skill must be unlocked by staff level. For example, a one-handed melee user must bring their staff to level 5 to put Spirit Spear in the free slot.
- A staff user already has staff skills on buttons 1–3. In practice, their free slot choice is therefore Heal.
- A one-handed melee user can also choose Heal.
- If no staff is equipped, the skill in the free slot works with a penalty (Section 8.5).
- Standalone spells and non-staff skills in the free slot are deferred to after the MVP.

### 8.4 Heal

- Heal affects the group. It heals the caster and nearby allies (e.g., within 10 meters).
- Each target is healed for 25% of the healer's max HP.
- Cooldown: 15 seconds.
- Unlocks at staff level 4.
- The healing amount is calculated from the healer. Therefore, a low-level healer heals a high-level player only a little.
- XP rules are in Section 4.
- Other healing types may be added later.

### 8.5 No-staff penalty

| Effect | With staff | Without staff (starting value) |
|---|---|---|
| Damage | 100% | 40% |
| Healing | 100% | 40% |
| Cooldown | ×1 | ×1.5 (e.g., 8 s → 12 s) |
| Crowd control duration (post-MVP) | 2 s | 0.5 s |

- These values are not hard-coded. Each skill's data has separate "no-staff multiplier" fields.
- Values are tuned per skill during testing.

## 9. Passives

- The MVP has four passives. The player equips two at the same time.
- Passive slots unlock at character levels 2 and 6.
- Equipped passives gain XP as monsters die and level up.
- Passives can be changed anywhere, without any restriction.

| Passive | Level 1 | Per level | Level 10 |
|---|---|---|---|
| Iron Body | +10% armor | +2% | +28% |
| Wolf's Fury | +5% damage | +1% | +14% |
| Eagle Eye | +2% crit chance | +0.5% | +6.5% |
| Steppe Breath | +10% stamina regeneration | +2% | +28% |

## 10. Stats

### 10.1 Base stats

Base stats grow with character level:

| Stat | Level 1 | Per level | Level 10 |
|---|---|---|---|
| Max HP | 100 | +20 | 280 |
| Max stamina | 100 | +5 | 145 |

Fixed base values:

- Stamina regeneration: 10 per second
- Crit chance: 5%
- Crit damage: 50% (a crit deals ×1.5 damage)

### 10.2 Item stat pool (7 stats)

| Pool | Stats |
|---|---|
| Weapon | Damage, crit chance (1–3%), crit damage (5–20%) |
| Armor and shield | Armor, max HP, max stamina (5–20), stamina regeneration (1–3 per second) |
| Amulet and ring | All 7 stats |

- Lines that scale with item level: damage, armor, max HP (Section 12).
- Lines with fixed ranges: crit chance, crit damage, max stamina, stamina regeneration.
- In code: `DAMAGE`, `CRIT_CHANCE`, `CRIT_DAMAGE`, `ARMOR`, `MAX_HP`, `MAX_STAMINA` and `STAMINA_REGENERATION`. Only `DAMAGE` is new.

### 10.3 Other rules

- Damage bonus, armor bonus and stamina regeneration bonus percentages come only from passives. These bonuses never appear as item lines, so inventory adds up only flat values.
- Crit chance is capped at 50%. The game server caps the character's total, because the base 5% and Eagle Eye are not in inventory.
- The damage type field is kept in the game server's code. In the MVP it takes a single value: raw damage (`RAW`). Items carry untyped `DAMAGE`.

## 11. Armor sets

The MVP has only the Ragged (`RAGGED_SET`) and Leather (`LEATHER_SET`) sets, and both are neutral. Pieces unlock in this order: chest, feet, hands, head. Set bonuses exist at every step: 2, 3 and 4 pieces.

| Set | Piece unlock levels | Armor per piece | HP per piece | 2-piece bonus | 3-piece bonus | 4-piece bonus |
|---|---|---|---|---|---|---|
| Ragged | 2, 3, 4, 5 | 3 | 5 | +10 max HP | +10 max stamina | +1 stamina regeneration per second |
| Leather | 7, 8, 9, 10 | 7 | 12 | +20 max HP | +15 max stamina | +2 stamina regeneration per second |

- Bonuses are cumulative. A player wearing 4 pieces receives the 2-, 3- and 4-piece bonuses.
- For example, a player wearing 3 Ragged pieces and the Leather chest armor receives the Ragged 2- and 3-piece bonuses, but not the 4-piece bonus.
- Shields are not part of sets (Section 7).
- The armor class choice (light and heavy) is deferred to after the MVP.

## 12. Item rules

| Rarity | Bonus lines | Price multiplier | Drops in the MVP? |
|---|---|---|---|
| Gray | 0 | ×1 | Yes (except jewelry) |
| Green | 1 | ×3 | Yes |
| Blue | 2 | ×9 | Yes |
| Purple | 3 | ×27 | Yes |
| Orange | 4 | ×81 | Yes |
| Red | 5 | ×243 | Yes |

- All rarities are enabled in the MVP.
- Each line is chosen with equal probability from the stats in the pool. The same stat can repeat on the same item. The 50% crit chance cap keeps extreme values in check.
- Jewelry is never Gray, because jewelry has no base stats. Inventory refuses a gray amulet or ring, and the portal's stand editor warns before an admin picks one.
- **Line scaling:** The values of damage, armor and max HP lines are calculated from the item level:

```text
Reference  = start + step × (item level − 1), rounded
Line value = reference × (10% + quality × 20%)
```

- The item level is the template's minimum level, from 1 to 100.
- Quality is a random number between 0 and 1.
- A line with a fixed range is worth min + quality × (max − min).
- Every line's value is rounded to the nearest whole number, halves up, and is at least 1, so every item stat stays whole and every line adds something.
- Each of the three stats has a start and a step: 8 and 2.6 for damage, 8 and 2.4 for armor, 30 and 6 for max HP. The damage reference for level 6 is 21, the base damage of the Curved Bronze Knife. The damage line therefore rolls between +2 and +6.
- A template's base stats and a set's bonuses are whole numbers from 0 to 10000, so no total overflows.
- **Storage:** The line's quality (0–1) is stored, not its value. The actual value is calculated on every read. This way, when ranges change later, existing items update as well.
- **Level requirement:** A weapon checks the level of its own weapon type. Armor, shields and jewelry check the character level.
- **Slots:** Main hand, off-hand, head, chest, hands, feet, neck and 2 rings. A two-handed weapon and a shield cannot be equipped together.
- There are no item ranks in the MVP.

## 13. Changes to the platform

### 13.1 Current state

`service-inventory`, as the [inventory design](inventory-design.md) describes it:

- Each item has two layers: a template (code, item type, base stats, price, an optional set) and an instance (rarity, bonus lines). A character owns its items.
- Final stat = template base stats + bonus lines. It is recalculated on every read. Changing a template affects everyone's items.
- There are six rarities. Each step adds one bonus line and triples the price.
- The stat pool has 15 stats, and the code fixes their ranges (`BonusPool`):
  - Weapon: physical, fire, ice, dread and divine damage (1–8), crit chance (1–3), crit damage (5–20)
  - Armor and shield: armor (1–5), max HP (5–30), fire, ice, dread and divine resistance (1–10), max stamina (5–20), stamina regeneration (1–3)
  - Amulet and ring: all 15 stats
- Each line is chosen with equal probability, and the same stat can repeat. A line stores its value, and every stat is a whole number.
- There are 9 slots. A two-handed weapon and a shield cannot be equipped together.
- A set bonus only works when all pieces are equipped. The Ragged and Leather sets exist only in local databases, from the game's seed script.
- A read and `inventory.changed` carry `equipmentStats`, the equipped items' final stats plus the full sets' bonuses ([ADR 0038](../adr/0038-inventory-adds-up-the-equipments-stats.md)). The game server doesn't use them yet.
- A template has no level, a weapon no type beyond one- or two-handed, and inventory knows no level.

`service-player` keeps one `level` and one `experiencePoints` per character, which only an admin sets.

### 13.2 Changes in service-inventory

1. The stat pool shrinks from 15 to 7 stats. The five damage types merge into `DAMAGE` (raw damage). The four resistances are removed. The new pool is in Section 10.2.
2. Damage, armor and max HP lines scale with item level (Section 12). The old fixed ranges of these lines (1–8, 1–5, 5–30) are no longer used.
3. A line stores its quality between 0 and 1, and every read calculates its value and rounds it, to at least 1.
4. Set bonuses become tiered. The 2-, 3- and 4-piece bonuses work separately and cumulatively, and `equipmentStats` adds the active ones. The read gives each item its set's code, and each set the character owns a piece of with its three bonuses, so the client can preview a change (Section 15).
5. A template gets a minimum level, which is also its item level. A weapon template also gets its weapon type.
6. Equipping checks the level requirement (Section 12). Inventory keeps the weapon levels and the character level on `character_inventories`, from service-player's events, as it keeps the owner from `player.created`. It applies an event only if its version is newer than the copy's, so a late event can't bring back an old level.
7. Inventory refuses a gray amulet or ring, and the portal's stand editor warns before an admin picks one.
8. Stat and pool names stay in the code. What each pool rolls, the fixed ranges, the scaling band and the references' starts and steps move to a committed `game-rules.yml`, with the starting coins, bag cells and sell share that `.env` holds today ([ADR 0041](../adr/0041-game-rules-live-in-a-committed-game-rules-yml-not-in-env.md)).
9. MVP content: Two tiers are defined for each item type (Section 7), and the tier 0 robe.
10. An admin's custom stand item may still pass its stat's range, with a quality above 1. This is fixed before the MVP's deployment.

The portal's template, set and custom item forms change with these, and so do the item events and audit's allow list ([ADR 0035](../adr/0035-a-catalog-change-is-an-event-that-carries-the-whole-template-or-set.md)). No item exists outside local databases, so the local database starts over, and the game's `tools/seed-platform-items.py` changes too. The crit chance cap is the game server's (Section 10.3).

`game-rules.yml` for item 8. Startup refuses a stat with neither a range nor a reference, or with both:

```yaml
game-rules:
  starting-coins: 100000   # high for tests until the MVP's deployment
  starting-outfit: [CLUB_WOOD, SMOCK_HEMP]   # worn by every new character (ADR 0046)
  coin-gifts:              # codes a purchase pays coins for, per copy
    BEGINNER_SET: 1000
  bag-cells: 1000
  sell-share-percent: 60
  pools:
    WEAPON: [DAMAGE, CRIT_CHANCE, CRIT_DAMAGE]
    ARMOR_PIECE: [ARMOR, MAX_HP, MAX_STAMINA, STAMINA_REGENERATION]
    JEWELRY: [DAMAGE, CRIT_CHANCE, CRIT_DAMAGE, ARMOR, MAX_HP, MAX_STAMINA, STAMINA_REGENERATION]
  ranges:                  # fixed ranges, at quality 0 and 1
    CRIT_CHANCE: { min: 1, max: 3 }
    CRIT_DAMAGE: { min: 5, max: 20 }
    MAX_STAMINA: { min: 5, max: 20 }
    STAMINA_REGENERATION: { min: 1, max: 3 }
  scaling-band-percent: { min: 10, max: 30 }   # of the reference, at quality 0 and 1
  references:              # start + step × (item level − 1), rounded
    DAMAGE: { start: 8, step: 2.6 }
    ARMOR: { start: 8, step: 2.4 }
    MAX_HP: { start: 30, step: 6 }
```

### 13.3 Changes in service-player

1. One level and XP per character give way to an XP and a level for each weapon type, skill and passive, which the game server's character read carries. The character level is the highest weapon level.
2. It keeps each character's loadout: two passives and the skill in the free slot.
3. It adds the XP the game server reports as gained in a session and keeps the higher level, ignoring a report the session has applied (Section 15).
4. It publishes a change of a weapon level or the character level, for inventory's equip checks, with the character's version, which it raises at every change, an admin's too.
5. The admin's stats endpoint sets these levels, for tests. An XP edit survives play, because a report adds only its gain, but a level lowered during play can come back.

### 13.4 Unchanged

The template–instance structure, recalculation on every read, the six rarities and their price multipliers, all rarities dropping, equal-probability line selection, repeating stats, the 9 slots and the two-handed weapon rule.

## 14. Damage formula

```text
Damage = Weapon damage (template + lines)
       × Skill multiplier
       × (1 + (skill level − 1) × 0.05)
       × (1 + damage bonus)
       × on crit: (1 + crit damage)

Damage reduction = Armor / (Armor + 10 × Monster level)
```

- In the MVP, monsters have no armor. Their durability comes only from HP.
- **Player to monster:** The damage from the formula is subtracted from the monster's HP.
- **Monster to player:** Monster damage × (1 − player's damage reduction) is subtracted from the player's HP.
- This replaces the [GDD](milestone-1-game-design-document.md)'s `max(1, base × multiplier − armor)`.
- Weapon damage is the `DAMAGE` in inventory's `equipmentStats`: the weapon's base damage plus every equipped damage line, jewelry's too.

## 15. Implementation notes

Who builds what, decided on 2026-12-13 ([ADR 0040](../adr/0040-a-characters-progress-lives-in-service-player-and-inventory-keeps-its-levels.md)):

| Piece | Builds |
|---|---|
| `service-inventory` | Templates, sets, rarities and lines, line scaling, the equip checks with the level requirements, and `equipmentStats` |
| `service-player` | The XP and level of each weapon type, skill and passive, the character level, and the loadout |
| Game server (`../tomb-tale`) | Combat: base stats by level, passives, skills, crits and their cap, damage reduction, the Heal skill, and XP from each kill |
| Game client (`../tomb-tale`) | The skill bar with its locked buttons, the passive picker, and Power and item comparison, worked out locally |
| Art (`../tomb-tale-blender`) | Item names and looks (Section 7) |

- The game server keeps no permanent data ([game server](game-server.md)). It reads a character's levels from service-player and its equipment from inventory when the player joins, and levels up in memory at once.
- It reports XP and levels to service-player over RabbitMQ after every gain, at most once a second per character (a setting), and everything on shutdown. A report carries the XP gained since the player joined, a session id made at join and a number rising within the session. service-player adds each row's difference from the session's previous report and keeps the higher level, so a repeat or a late report changes nothing and two sessions' gains both land. The broker keeps a confirmed report while service-player is down ([ADR 0044](../adr/0044-the-game-server-sends-what-it-must-not-lose-as-events-over-rabbitmq.md)).
- Only the game server holds the XP table, because the reports carry the levels.
- A level-up reaches inventory with the next report and service-player's event, so a weapon that drops at the level it needs can be worn soon after.
- A loadout change goes through the game server, which knows the live levels, and the server saves it in service-player. An effect inside the world goes through the server, as a potion does ([inventory design](inventory-design.md#who-calls-inventory)).
- Combat numbers (skills, passives, the XP table, base stats and unlocks) are game data in the Unity project, as `SkillDefinition` is today. Item numbers stay in inventory.
- All numeric values are stored as data. For example, each skill's data has separate "no-staff multiplier" fields, and each XP category has its own XP gain coefficient.
- Final stats are recalculated on every read. This is the existing inventory behavior and must be kept.
- Suggestion: Damage should be carried in a structure that can later be split into typed parts (e.g., a list of type and amount). This way, the damage pipeline does not have to be rewritten when the nature system is added.
- For XP distribution, each monster must keep records of the players and skills that hit it.
- Proximity distances for group XP and Heal are stored as data.
- Stat, damage and XP calculations run on the game server (FishNet, server-authoritative), apart from the equipment's totals, which inventory adds up ([ADR 0038](../adr/0038-inventory-adds-up-the-equipments-stats.md)). For combat, the server adds the base stats for the character's level to `equipmentStats`, applies the passives' percentages, then caps crit chance (Section 10). It recalculates when the player joins, on each `inventory.changed`, at a level-up and at a passive change, and stores nothing.
- The client works out the same numbers for display, with the same C# formula, so comparing items sends no request. It adds up the outfit the player would wear, runs the formula on it and on the current outfit, and shows the difference. Its inputs are inventory's read, with each item's final stats and set, the live levels and chosen passives, which the server sends at join and when they change, and the game data in its build. Combat uses only the server's numbers, so a changed client fools only itself.
- The set rule, counting the worn pieces of each set and adding each bonus reached, lives in inventory and in the client, and 16.1 and 16.7 test both. A client must run the server's version of the game data.
- The post-MVP status effects (Burn, Slow, Attack Reduction, Absorb Shield, Holy Might) will be managed by a single mechanism (Section 17.7). The MVP does not need this mechanism.

## 16. Test examples (MVP)

Combat keeps decimals, and its rounding rule is not defined yet. Inventory rounds each line to a whole number (Section 12). 16.6 and 16.7 test inventory, and the rest test the game server. 16.1 and 16.7 also test the client (Section 15).

### 16.1 Damage, defense and Power

Inputs:

- Character level 6, one-handed melee level 6
- Curved Bronze Knife (tier 2 one-handed melee weapon): base damage 21, Blue rarity, lines +4 damage and +2% crit chance
- Skill levels: Strike 6, Cleave 4, Sunder 2 (average 4)
- Ragged set, 4 pieces: 12 armor, 20 HP, 2-piece bonus +10 HP, 3-piece bonus +10 max stamina, 4-piece bonus +1 stamina regeneration per second
- Bronze-Rimmed Shield (tier 2): 8 armor
- Passives: Iron Body level 5 (+18% armor), Wolf's Fury level 1 (+5% damage)
- Target: level 6 monster

| Value | Calculation | Expected result |
|---|---|---|
| Weapon damage | 21 + 4 | 25 |
| Crit chance | 5% + 2% | 7% |
| Cleave damage (no crit) | 25 × 1.3 × 1.15 × 1.05 | ≈ 39.24 |
| Cleave damage (crit) | 39.24375 × 1.5 | ≈ 58.87 |
| Armor | (12 + 8) × 1.18 | 23.6 |
| Max HP | 200 + 20 + 10 | 230 |
| Max stamina | 100 + 5 × 5 + 10 | 135 |
| Stamina regeneration | 10 + 1 | 11 per second |
| Damage reduction (level 6 monster) | 23.6 / (23.6 + 60) | ≈ 0.2823 |
| Power: attack | 25 × 1.05 × (1 + 0.07 × 0.5) × 1.15 | ≈ 31.244 |
| Power: durability | 230 / (1 − 0.2823) | ≈ 320.47 |
| Power | √(31.244 × 320.47) | ≈ 100.06 |

### 16.2 XP distribution

- Player: character level 6, one-handed melee level 6, effective level 6
- Monster: normal level 5 monster, base XP 50 (example value)
- Capped monster level 5, difference −1 → multiplier 80% → 40 XP (all XP gain coefficients are 1)
- The player hit the monster with Strike and Cleave. Sunder was not used.
- Equipped passives: Iron Body and Wolf's Fury

| Receiver | Expected XP |
|---|---|
| One-handed melee | 40 |
| Strike | 40 |
| Cleave | 40 |
| Sunder | 0 |
| Iron Body | 40 |
| Wolf's Fury | 40 |

### 16.3 Effective level

| Case | Weapon level | Character level | Effective level | XP multiplier against a level 3 monster |
|---|---|---|---|---|
| Player switching to the staff | 1 | 6 | 3 | 100% |
| New character | 1 | 1 | 1 | 130% |

### 16.4 Group XP

Example base XP table: monster level × 10.

- Player A: effective level 8
- Player B: effective level 4
- Monster: normal level 7 monster

| Player | Capped monster level | Base XP | Difference | Multiplier | XP gained |
|---|---|---|---|---|---|
| A | 7 | 70 | −1 | 80% | 56 |
| B | 6 (cap: 4 + 2) | 60 | +2 | 130% | 78 |

### 16.5 Heal

- The healer's max HP is 230, and Heal is level 1.
- With a staff, the healing amount per target: 230 × 0.25 = 57.5
- The healer is missing 40 HP, and a nearby ally is missing 100 HP: effective healing 40 + 57.5 = 97.5 → Heal gains 97.5 XP.
- With a one-handed melee weapon (no-staff multiplier 40%): 57.5 × 0.4 = 23 per target

### 16.6 Line scaling

- Curved Bronze Knife (item level 6, damage reference 21), damage line:
  - Quality 0 → 21 × 0.10 = 2.1 → +2
  - Quality 0.5 → 21 × 0.20 = 4.2 → +4
  - Quality 1 → 21 × 0.30 = 6.3 → +6

### 16.7 Tiered set bonus

- 3 Ragged pieces + Leather chest armor: Ragged 2- and 3-piece bonuses are active (+10 max HP, +10 max stamina), and the Ragged 4-piece bonus is inactive.

## 17. Post-MVP: Nature system (not to be implemented now)

### 17.1 Summary

A nature is a passive system that introduces damage types. The player uses one nature at a time. The equipped nature gains XP as monsters die, under the same rule as passives, and levels up (1–10). The active nature converts part of the raw damage into its own type, and the converted portion is slightly amplified. Each nature has a role and two signature effects: a personal effect that benefits the user and a group effect that benefits the group. Monsters can have natures too.

### 17.2 Natures

| Nature | Role | Personal effect | Group effect | Opposite nature |
|---|---|---|---|---|
| Fire | Damage | Burn: part of the hit damage is dealt again as damage over time | Burning enemies take more damage from everyone | Ice |
| Ice | Control | Brittle: the user has a higher crit chance against slowed enemies | Slow: enemies that are hit are slowed | Fire |
| Divine | Group protection | Holy Might: after a hit, the user's healing is boosted for a few seconds | Absorb Shield: for the user and nearby allies | Dread |
| Dread | Survival | Life Steal: part of the hit damage returns to the user as HP | Attack Reduction: enemies that are hit deal less damage | Divine |

- Each nature has two effects, so the number of effects is equal across natures.
- Each nature is useful both solo and in a group.
- Divine's personal effect works best together with Heal. This turns Divine into a group healer.

### 17.3 Raw damage and conversion

- Conversion rate = nature rate × weapon nature affinity.
- Nature rate: 10% at level 1, +10% per level, 100% at level 10.
- Nature affinity: one-handed melee 0.5, staff 1.0. New weapons get their own value (e.g., bow 0.5).
- The converted portion is amplified: 2% at level 1, +2% per level, 20% at level 10. No separate extra damage part is added.

| Nature level | Nature rate | One-handed melee conversion | Staff conversion | Amplification |
|---|---|---|---|---|
| 1 | 10% | 5% | 10% | 2% |
| 5 | 50% | 25% | 50% | 10% |
| 10 | 100% | 50% | 100% | 20% |

### 17.4 Signature effect strength

How much a signature effect depends on nature affinity is controlled by a parameter:

```text
Effect strength = Base effect strength × (1 − w + w × Nature affinity)
w = Signature effect affinity weight (between 0 and 1, default 0)
```

- When w = 0, the effect is independent of nature affinity. One-handed melee weapons and staves receive the full effect. This is the current decision.
- When w = 1, the effect scales fully with nature affinity. A one-handed melee weapon (affinity 0.5) receives the effect at half strength.
- When w = 0.5, a one-handed melee weapon receives the effect at 75% strength and a staff at 100%.
- The parameter changes the magnitude of an effect (a percentage or an amount). It does not change durations.
- The parameter is stored as data. If needed, it can take a separate value per nature or per effect.
- Damage-based effects (Burn, Life Steal) are calculated from the hit's damage before conversion.

Example values (level 5):

| Effect | Example value | Duration |
|---|---|---|
| Burn | 30% of the hit damage | 3 s |
| Damage taken increase on burning enemies | 10% (6% at level 1, +1% per level, 15% at level 10) | While burning |
| Brittle | +10% crit chance | — |
| Slow | 25% | 2 s |
| Holy Might | Healing +20% | 3 s |
| Absorb Shield | 5% of the user's max HP | 3 s |
| Life Steal | 5% of the hit damage | — |
| Attack Reduction | 10% | 4 s |

The level values of the damage taken increase on burning enemies are decided. All other values in the table are examples.

### 17.5 Weakness, resistance and same-nature matchups

- **Only monsters have weaknesses.** A monster takes 25% more damage from its opposite nature. Players have no weaknesses.
- **Both sides have resistances.** Everyone takes 25% less damage from their own nature.
- The attacks of monsters with a nature are entirely of that nature.
- **Against a monster of the same nature, all advantages of the nature are cancelled.** The converted portion is not amplified. None of the personal or group effects work. The converted portion also suffers the 25% resistance.
- Weakness and resistance apply only to nature damage, that is, to the converted portion.
- Players have no separate resistance stat. Resistance comes from the nature.
- Monsters without a nature are neutral.

### 17.6 When effects trigger

| Effect | Kind | When it triggers | Where it goes | Times per skill use |
|---|---|---|---|---|
| Fire: Burn | Personal | On every hit | The enemy that is hit | Separately for each enemy hit |
| Fire: damage taken increase | Group | Together with Burn | The enemy that is hit | Separately for each enemy hit |
| Ice: Slow | Group | On every hit | The enemy that is hit | Separately for each enemy hit |
| Ice: Brittle | Personal | On every hit against a slowed enemy | The user's hit | On every hit |
| Divine: Absorb Shield | Group | When the skill hits its first enemy | The user and nearby allies | Once |
| Divine: Holy Might | Personal | When the skill hits its first enemy | The user | Once |
| Dread: Attack Reduction | Group | On every hit | The enemy that is hit | Separately for each enemy hit |
| Dread: Life Steal | Personal | On every hit | The user | Proportional to hit damage |

- For effects that go to enemies, the number of enemies hit causes no problem, because each enemy carries its own effect.
- Life Steal is proportional to hit damage, so it gives no extra gain on area skills.
- Absorb Shield and Holy Might are fixed effects that go to players. They are therefore created only once per skill use.
- There is no Absorb Shield until the Divine player makes their first hit. This is a deliberate cost: the Divine player must attack to protect the group.
- A Divine player who attacks often keeps the shield up almost all the time. The shield amount must be tuned carefully in balance tests.

### 17.7 Effect rules

- **Nature effects do not stack.** A target carries only one effect of each type. The effect's values are calculated from the player who applied it.
- **A stronger effect replaces the old one, and a weaker effect is ignored.** Strength is compared by nature level. A new effect of equal level refreshes the old one. This rule works the same way for Burn, Slow, Attack Reduction, Absorb Shield and Holy Might.
- **Nature effects work at full strength on bosses too.**

### 17.8 Suggested calculation order

**Player to monster:**

1. Hit damage is calculated with the MVP formula (including crits). If the target is slowed and the attacker uses the Ice nature, Brittle is added to crit chance. Damage-based signature effects are calculated from the damage in this step.
2. Conversion: The conversion rate share of the damage becomes nature damage. The rest stays raw damage.
3. Amplification: Nature part × (1 + amplification). Not applied against a monster of the same nature.
4. Weakness and resistance: Nature part × 1.25 (opposite nature) or × 0.75 (same nature).
5. If the target is burning: (raw + nature) × (1 + damage taken increase). The hit that starts the Burn does not benefit from this increase. The increase applies to later damage.
6. The result is subtracted from the monster's HP.

**Monster to player:**

1. Take the monster's damage. If Dread's Attack Reduction is active: × (1 − reduction).
2. If the monster has a nature, its attack is of that nature. If the player has the same nature: × 0.75.
3. Apply armor damage reduction.
4. If an Absorb Shield is active, the damage is taken from the shield first.
5. The remaining damage is subtracted from HP.

### 17.9 Items and other systems

- Items have no nature-specific lines. A generic "nature power" line strengthens the effects of the active nature.
- Life Steal comes only from Dread, and Slow comes only from Ice.
- The gem and rune system is not defined yet. Its scope will be decided after play testing.
- There is no separate multiplier layer for spell damage. If needed, the effect of natures on staff skills can be strengthened.
- Visuals: Each skill has a single effect. Its color and impact particle change with the nature.

### 17.10 Example calculations

Level 5 Fire nature, a 100-damage hit (excluding the damage taken increase from Burn):

| Target | One-handed melee (25% conversion) | Staff (50% conversion) |
|---|---|---|
| Monster without a nature | 75 + 27.5 = 102.5 | 50 + 55 = 105 |
| Ice monster (weak to Fire) | 75 + 27.5 × 1.25 = 109.375 | 50 + 55 × 1.25 = 118.75 |
| Fire monster (same nature) | 75 + 25 × 0.75 = 93.75 | 50 + 50 × 0.75 = 87.5 |

Other examples (level 5, using the example values in Section 17.4):

- **Burn (w = 0):** A 100-damage hit deals 30 Burn damage with both a one-handed melee weapon and the staff.
- **Burn (w = 0.5):** 100 × 0.30 × 0.75 = 22.5 Burn damage with a one-handed melee weapon, 30 with the staff.
- **Damage taken increase:** A one-handed melee user's 40-damage hit deals 44 damage to a burning enemy.
- **Effect replacement:** A level 7 Fire player sets an enemy on fire (+12%). A level 4 Fire player hits it, and the Burn does not change. A level 9 Fire player hits it, and the Burn refreshes with that player's values (+14%).
- **Brittle:** A player with 7% crit chance hits a slowed enemy with 17% crit chance.
- **Holy Might:** Heal's 57.5 healing per target becomes 57.5 × 1.2 = 69 while Holy Might is active.
- **Life Steal:** A 100-damage hit gives the user 5 HP.
- **Attack Reduction:** A monster that hits for 40 hits for 36. The result is also 36 for bosses.
- **Absorb Shield:** A player with 230 max HP creates an 11.5-point shield. For a hit reduced to 30 by armor, 11.5 is taken from the shield and 18.5 from HP.

## 18. Deferred to post-MVP

- Armor class choice at level 10: Light armor gives faster movement (e.g., +3% movement speed per piece, +12% with 4 pieces). Heavy armor gives more armor. A medium class may also be added. Sets: Wolf Pelt (light) and Lamellar (heavy).
- Nature system (Section 17)
- Gem and rune system (scope not yet decided, to be shaped after play testing)
- Generic "nature power" item line
- Other healing types
- Standalone spells (e.g., freeze) and non-staff skills in the free slot
- Whirlwind and new weapon skills
- New weapon types and new item tiers
- Two-handed melee weapons, such as the art's Crescent Axe, which stay hidden until their skills exist
- Cooldown reduction, attack speed and movement speed stats (Life Steal stays exclusive to Dread)
- Adding stamina stats to the Power formula
- If needed, adding Power to XP as a small multiplier (at most ±20%)
- Item ranks

## 19. Open questions and undefined values

**MVP:**

- The values of the shared XP table. It is decided that all categories use the same table, but the values are not defined yet.
- The monster base XP table. The examples use monster level × 10.
- Monster stats (HP, damage, attack speed).
- The unlock level of tier 2 weapons, shields and jewelry. It is currently proposed as 6, while the Leather set starts at 7.
- Rarity drop rates: a first guess is in `game-rules.drops`, tuned once enemies exist.
- The rounding rule in combat. Inventory rounds each line to a whole number (Section 12).
- **Retuning the XP table.** Are levels recalculated from XP, so they can fall below what a worn item needs, or kept?
- Heal's stamina cost.
- Proximity distances: group XP (e.g., 30 meters), Heal (e.g., 10 meters).
- Skill ranges, the angle and length of the V-shaped area, and projectile speeds.

**Post-MVP:**

- How monster natures are distributed across zones. Each nature should have zones where it stands out. For example, if burial mound dungeons are mostly Dread, Divine stands out there.
- At which level natures unlock.
- The nature swap rule (expected to work like passives: anywhere and without restriction).
- The exact values and durations of signature effects (the values in Section 17.4 are examples).
- Divine's personal effect is unused for a player who does not use Heal. If needed, it can be replaced with an effect that enlarges the user's own shield.
- The details of light and heavy armor.
- The gem and rune system.
