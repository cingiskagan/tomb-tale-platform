# Combat

Stats, HP, stamina, skills, passives, damage and how enemies fight. All of it runs on the [game server](game-server.md#authority).

**Not built yet:** stats, stamina, HP regeneration, the seven skills, the passives, the damage formula, Power and hit stun. Today the arena's skeletons and the player's one fireball do fixed damage.

## Base stats

| Stat | Level 1 | Per character level | Level 10 |
| --- | --- | --- | --- |
| Max HP | 100 | +20 | 280 |
| Max stamina | 100 | +5 | 145 |

The same at every level: stamina regeneration 10 per second, crit chance 5%, and crit damage 50%, so a crit deals ×1.5.

## A character's stats

The server works them out at the join, on each `inventory.changed`, at a level-up and when a passive changes. It stores nothing.

1. It adds the base stats for the character's level to `equipmentStats`, which [inventory adds up](items.md#telling-the-game-server).
2. It applies the passives' percentages.
3. It caps crit chance at 50%. The cap is the server's, because the base 5% and Eagle Eye aren't in inventory.

## HP

- An enemy's hit lowers it. At 0 the character is dead ([what happens then](town-and-dungeon.md)).
- Heal restores it in combat. Healing potions come later.
- Out of combat it regenerates: from 5 seconds after combat ends, 5% of max HP per second, so a full refill takes 20 seconds. It never passes max HP, and a dead character doesn't regenerate.
- A character is in combat while any monster targets them or a member of their group, and leaves it when none does. Taking or dealing damage alone doesn't decide it, so backing off a few steps doesn't start the regeneration.

## Stamina

- It is the only pool, whatever the weapon.
- It regenerates at every server tick, up to max stamina.
- Each skill costs its own amount. An attack that costs more than the character has doesn't start.

## The skill bar

Four buttons, always on screen, on mobile too. Each is locked until its skill [unlocks](levels.md#what-unlocks-when). Buttons 1 to 3 come from the worn weapon, and without one they stay locked. Button 4 (R) is the free slot.

| Button | One-handed melee | Staff | Effect | Damage | Cost |
| --- | --- | --- | --- | --- | --- |
| 1, basic attack | Strike | Spirit Bolt | one target | 100% weapon damage | none |
| 2, cone attack | Cleave | Spirit Wave | enemies in a V in front | 130% weapon damage | 20 stamina |
| 3, focused attack | Sunder | Spirit Spear | one target, strong | 250% weapon damage | 35 stamina, 6 s cooldown |

- One-handed weapons attack at close range, and the staff from a distance.
- Staff skills look like fire in the MVP, but deal raw damage. They have no nature of their own.

### The free slot

- It holds one of the staff's three skills, or Heal. The skill must be unlocked by the staff's level: for Spirit Spear, a one-handed player first brings their staff to level 5.
- A staff player already has the three skills, so in practice they pick Heal. A one-handed player can pick Heal too.
- With no staff in hand, the skill works with a penalty:

| | With a staff | Without |
| --- | --- | --- |
| Damage | 100% | 40% |
| Healing | 100% | 40% |
| Cooldown | ×1 | ×1.5, so 8 s becomes 12 s |
| How long a freeze or stun lasts, after the MVP | 2 s | 0.5 s |

These are starting values. Each skill's data has its own fields for them, tuned per skill.

### Heal

- It heals the caster and the allies nearby, for example within 10 meters. The distance is data.
- Each target gets 25% of the healer's max HP, times the skill level's factor in the [damage formula](#damage). So a low-level healer heals a high-level player only a little.
- Cooldown 15 seconds.

## Passives

The MVP has four. A player equips two at a time, and changes them in the game client anywhere, with no restriction.

| Passive | Level 1 | Per level | Level 10 |
| --- | --- | --- | --- |
| Iron Body | +10% armor | +2% | +28% |
| Wolf's Fury | +5% damage | +1% | +14% |
| Eagle Eye | +2% crit chance | +0.5% | +6.5% |
| Steppe Breath | +10% stamina regeneration | +2% | +28% |

## Damage

```text
Damage = weapon damage
       × skill multiplier
       × (1 + (skill level − 1) × 0.05)
       × (1 + damage bonus)
       × on a crit: (1 + crit damage)

Damage reduction = armor / (armor + 10 × monster level)
```

- Weapon damage is the `DAMAGE` in `equipmentStats`: the weapon's base damage plus every worn damage line, jewelry's too.
- **Player to monster:** all of it comes off the monster's HP. Monsters have no armor in the MVP, so only HP makes them last.
- **Monster to player:** monster damage × (1 − the player's damage reduction).
- The MVP has one damage type, raw damage (`RAW`). It is a type, not "damage before armor". The type lives in the game server's code, and items carry an untyped `DAMAGE`. If the server carries damage as a list of types and amounts, [natures](natures.md) can come later without a rewrite.

## Power

One value for comparing items, for a dungeon's recommended power, and for following a typical player in balance tests. **It doesn't affect XP.**

```text
Attack           = weapon damage × (1 + damage bonus)
                   × (1 + crit chance × crit damage)
                   × (1 + (average weapon skill level − 1) × 0.05)
Damage reduction = armor / (armor + 10 × character level)
Durability       = max HP / (1 − damage reduction)
Power            = √(attack × durability)
```

- The average is over the worn weapon's unlocked skills.
- The damage reduction is against a monster of the character's own level.
- Stamina stats don't count in the MVP.

### In the client

- The client works out the same numbers with the same C# formula, so comparing items sends no request. It adds up the outfit the player would wear, runs the formula on it and on the current one, and shows the difference.
- Its inputs are inventory's read, with each item's final stats and set, the [live levels and passives](levels.md#the-loadout) from the server, and the game data in its build. So a client must run the server's version of the game data.
- Combat uses only the server's numbers, so a changed client fools only itself.

## Enemies

The server moves each enemy between four states:

- **Idle:** it stands at its spawn point and looks for a target within its aggro radius.
- **Chase:** it goes straight for a player who enters that radius.
- **Attack:** within its attack range, it stops and strikes.
- **Death:** at 0 HP it plays its death, stops colliding, and disappears after a set time.

**Not built yet:** an enemy that gets 15 m from its spawn point, or reaches the camp's fences or gates, gives up, goes back and heals fully. It ignores players on the way, so nobody can pull it back and forth (owner, 2026-12-27).

Who attacks first and who waits differs per creature: `../tomb-tale-blender/docs/creatures.md`.

## Hits

- The server checks simple shapes, boxes or capsules. A strike opens a hitbox in front of the attacker for a time set in seconds, not by the animation. Where it meets a hurtbox, it hits.
- A hit interrupts the target's movement a little (hit stun), so the players feel it.

## Examples

**Damage and Power**, for the game server and the client. A level 6 character with one-handed melee level 6, against a level 6 monster:

- `KNIFE_BRONZE`, blue, base damage 21, with lines of +4 damage and +2% crit chance
- Strike 6, Cleave 4, Sunder 2, so 4 on average
- Four Ragged pieces: 12 armor, 20 HP, and the set's three bonuses (+10 max HP, +10 max stamina, +1 stamina regeneration)
- `SHIELD_ROUND`: 8 armor
- Iron Body level 5 (+18% armor), Wolf's Fury level 1 (+5% damage)

| Value | Calculation | Result |
| --- | --- | --- |
| Weapon damage | 21 + 4 | 25 |
| Crit chance | 5% + 2% | 7% |
| Cleave, no crit | 25 × 1.3 × 1.15 × 1.05 | ≈ 39.24 |
| Cleave, crit | 39.24375 × 1.5 | ≈ 58.87 |
| Armor | (12 + 8) × 1.18 | 23.6 |
| Max HP | 200 + 20 + 10 | 230 |
| Max stamina | 100 + 5 × 5 + 10 | 135 |
| Stamina regeneration | 10 + 1 | 11 per second |
| Damage reduction | 23.6 / (23.6 + 60) | ≈ 0.2823 |
| Power: attack | 25 × 1.05 × (1 + 0.07 × 0.5) × 1.15 | ≈ 31.244 |
| Power: durability | 230 / (1 − 0.2823) | ≈ 320.47 |
| Power | √(31.244 × 320.47) | ≈ 100.06 |

**Heal**, for the game server. The healer has 230 max HP, and Heal is level 1:

- With a staff, each target gets 230 × 0.25 = 57.5.
- The healer misses 40 HP and an ally nearby 100: 40 + 57.5 = 97.5 HP really healed, so Heal gains 97.5 XP.
- With a one-handed weapon: 57.5 × 0.4 = 23 for each target.

## Open

- **Monster stats:** HP, damage and attack speed. Before the first enemy, research how other ARPGs pace their fights, with sources (owner, 2026-12-19). Borrow the pace, not the numbers: hits to kill a normal, an elite and a boss, hits a player survives, and the best item against a plain one. Prefer a start and a step per level, like the [item lines](items.md#bonus-lines). From memory, unchecked: Diablo 3's damage reduction is armor / (armor + 50 × monster level), the shape of ours with 10.
- Rounding in combat. It keeps decimals for now, while inventory rounds each line.
- Heal's stamina cost, and how near "nearby" is.
- The skills' ranges, the angle and length of the V, and the projectiles' speeds.
