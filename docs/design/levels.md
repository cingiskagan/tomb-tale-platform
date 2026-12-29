# Levels

Weapons, skills and passives level through use. This file has the XP rules, what each level unlocks, and how levels travel from the game server to the platform ([ADR 0040](../adr/0040-a-characters-progress-lives-in-service-player-and-inventory-keeps-its-levels.md)).

**Not built yet:** the game server's half, so XP, level-ups, unlocks, the choice of passives and the reports. The platform's half is built: it applies reports, saves the loadout and checks levels at the equip.

## What has a level

- **Weapon type:** gains XP from monsters killed while a weapon of that type is worn.
- **Skill:** gains XP when used. Its level raises its [damage or healing](combat.md#damage).
- **Passive:** gains XP while equipped.
- **Character level:** has no XP of its own. It is the highest weapon level, so it never falls in play. It raises the [base stats](combat.md#base-stats).

Weapons, skills and passives share one XP table. How fast each kind levels depends only on how much XP it gains. In the MVP every level goes from 1 to 10.

## What unlocks when

| Level | By weapon level, for each weapon type | By character level |
| --- | --- | --- |
| 1 | Basic attack | |
| 2 | | Passive slot 1 |
| 3 | Cone attack | |
| 4 | Staff only: Heal | Free slot (R) |
| 5 | Focused attack | |
| 6 | | Passive slot 2 |
| 10 | | Act 1's final dungeon |

Items unlock at their [minimum level](items.md#the-mvps-items), and with them every character level from 2 to 10 brings something.

## XP from a kill

```text
Effective level      = floor((worn weapon's level + character level) / 2)
Capped monster level = min(monster level, effective level + 2)
Difference           = capped monster level − effective level
XP gained            = base XP(capped monster level) × type multiplier
                       × level difference multiplier × XP gain coefficient
```

| Difference | Level difference multiplier |
| --- | --- |
| −3 or lower | 20% |
| −2 | 50% |
| −1 | 80% |
| 0 | 100% |
| +1 | 115% |
| +2 | 130% |

- **Base XP** comes from a table, by monster level.
- **Type multiplier:** normal 1, elite 1.5, boss 3.
- **The cap** counts a monster as at most 2 levels above the effective level. It mainly stops a strong player from levelling a weak one too fast with very high monsters.
- **XP gain coefficient:** weapons, skills and passives have one each, 1 by default. To level skills more slowly, theirs becomes 0.8, for example.
- **Without a weapon,** no weapon gains XP, and the effective level is the character level.

Each of these gets the whole amount. It isn't split:

- the worn weapon's type
- every attack skill that hit the monster at least once, the basic attack included
- every equipped passive

A skill that wasn't used or didn't hit gets nothing. A staff skill in the free slot gains its own XP, but the weapon XP goes to the type in hand, so to one-handed melee and not to the staff. For all this, each monster keeps a record of the players and skills that hit it.

**Heal** gains nothing from a kill. It gains 1 XP for each HP it really heals, over all its targets, overheal left out, × its XP gain coefficient. The level difference multiplier doesn't apply.

### In a group

- When a monster dies, every group member nearby can gain XP, for example within 30 meters. The distance is data.
- Each member works out their own XP from their own effective level and gets all of it. So the gap between members closes by itself: a strong player gains little from low monsters, and a weak one more from high monsters, up to the cap.
- Nobody gains XP from a monster they never hit, so low-level players must join the fight (owner, 2026-12-29). The worn weapon and the passives need at least one hit by the player, and a skill needs its own.
- Heal also gains XP from healing group members.

## A level-up

- It counts at once, in the game server's memory.
- **A new character level fills HP and stamina** (owner, 2026-12-29): the server sets both to their new max. A weapon level that rises while still below the character level fills nothing.
- It reaches inventory with the next report and service-player's event. So a weapon that drops at the level it needs can be worn soon after.

## The loadout

- service-player keeps each character's loadout: two passives and the skill in the free slot.
- A change goes through the game server, which knows the live levels and so what is unlocked. The server saves it in service-player over REST, not RabbitMQ, because the player waits for the answer and can try again.
- The server sends the live levels and the chosen passives to the client at the join and when they change.

## Progress reports

The game server reads a character's levels from service-player when the player joins. Only the server holds the XP table, so its reports carry the levels too.

- It sends `character.progress-reported` v1 on `game.events`, [as it sends any event](events.md#from-the-game-server): after every gain, at most once a second per character (a setting), and everything that is left when it shuts down.
- `data` carries `playerPublicId`, `characterPublicId`, `sessionId` (a UUID made at the join), `reportNumber` (from 1, rising within the session) and `gains`, a list of `{kind, code, experiencePoints, level}`.
- `experiencePoints` is the XP gained since the join, so it never falls within a session. `level` is the level the server holds now. Each report lists every row of the session's earlier ones, so the newest holds all their gains.
- service-player adds each row's difference from the session's previous report and keeps the higher level. It ignores a number it has applied. So a repeat or a late report changes nothing, and two sessions' gains both land, in any order ([ADR 0044](../adr/0044-the-game-server-sends-what-it-must-not-lose-as-events-over-rabbitmq.md)).
- A report that no retry can fix goes to `player.progress-reported.dlq` at once: it is broken, its character is unknown, or something from the session's earlier reports is missing.
- Audit doesn't take these reports, because they are gameplay data. `character.levels-changed` records every level change.

## Inventory's copy

Inventory needs the levels for its [equip check](items.md#equipping).

- service-player sends `character.levels-changed` on `player.events` when a weapon level or the character level changes, or a weapon type gets its first row. It carries every weapon type's level, the character level and a version.
- The version rises at every applied report and every admin edit, under the character's lock. A consumer keeps an event only if its version beats the one it holds, so a late event can't bring an old level back.
- Inventory keeps the newest levels on the [character's row](items.md#the-character-lock). A weapon type it has no level for is at level 1.
- An event for a character inventory doesn't know yet is retried, and then waits in `inventory.character-levels-changed.dlq`.

## Admin edits

For tests, the portal sets any XP and level of a character. An XP edit survives play, because a report adds only its gain. A level lowered during play can come back.

## Examples

They test the game server.

**A kill.** Character level 6, one-handed melee level 6, so effective level 6. A normal level 5 monster with base XP 50 (an example value), hit with Strike and Cleave, not with Sunder. Iron Body and Wolf's Fury are equipped. The difference is −1, so 80%, with every coefficient at 1.

| Receiver | XP |
| --- | --- |
| One-handed melee | 40 |
| Strike, Cleave | 40 each |
| Sunder | 0 |
| Iron Body, Wolf's Fury | 40 each |

**The effective level**, against a level 3 monster:

| Case | Weapon level | Character level | Effective level | Multiplier |
| --- | --- | --- | --- | --- |
| Player switching to the staff | 1 | 6 | 3 | 100% |
| New character | 1 | 1 | 1 | 130% |

**A group**, on a normal level 7 monster, with base XP = monster level × 10:

| Player | Effective level | Capped monster level | Base XP | Difference | Multiplier | XP |
| --- | --- | --- | --- | --- | --- | --- |
| A | 8 | 7 | 70 | −1 | 80% | 56 |
| B | 4 | 6 (cap: 4 + 2) | 60 | +2 | 130% | 78 |

## Open

- The XP table's values, and the base XP table's. The examples use monster level × 10.
- When the XP table is retuned: are levels worked out again from XP, so they can fall below what a worn item needs, or kept?
- The level of tier 2 weapons, shields and jewelry. It is 6 for now, while the Leather set starts at 7.
- A character who is dead when a group kill raises their level: does HP fill?
- How near "nearby" is for group XP.
- Whether service-player takes over the XP table later.
