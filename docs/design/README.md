# Design

One file per game system. Each says what the player sees, which piece does it, which messages it needs and what is still open.

| File | Holds |
| --- | --- |
| [pathway](pathway.md) | The order of work, the milestones, and what waits until after the MVP |
| [items](items.md) | Templates and copies, rarity, bonus lines, sets, equipping, the bag, the character lock |
| [economy](economy.md) | What a new player gets, coins, prices, dealers, purchases, the marketplace |
| [drops](drops.md) | Coins and items from a dead enemy, from the kill to the bag |
| [levels](levels.md) | Levels, XP, what unlocks when, the loadout, progress reports |
| [combat](combat.md) | Stats, HP, stamina, skills, passives, damage, Power, how enemies fight |
| [town and dungeon](town-and-dungeon.md) | The town, a dungeon run, layouts, the dungeon lock |
| [game server](game-server.md) | The Unity server: its process, connecting, authority, transport, scaling |
| [events](events.md) | The shape of every event, and the rules for a new one |
| [natures](natures.md) | The nature system, after the MVP |
| [log policy](log-policy.md) | What is recorded, where, and what never is |
| [data store research](data-store-research.md) | The research behind ADR 0026, frozen |

**Not built yet** marks what no code does: a whole file, a section or one bullet. The commit that builds it takes the mark away. For the Unity side, the marks are of 2026-12-27, and `../tomb-tale/doc` is newer.

## The game

An online ARPG with Diablo-style combat, low-poly art and a PvE focus, on Android through the Play Store and on desktop through Steam. No browser build and no PvP are planned. The engine is Unity. The MVP is Act 1, up to level 10.

- There are no classes, and no stat or skill points to spend. Anyone can become anything, and the only limit is time.
- A build is what a player equips at the same time: four skill buttons, two passives, the equipment and, after the MVP, one nature.
- Weapons, skills and passives level through use.
- The system starts simple and grows step by step. Don't build the parts [after the MVP](pathway.md#after-the-mvp) now, but write the MVP's code so that they fit in later without major rework.
- The numbers are placeholders. No number we tune is hard-coded: it is data, tuned in tests.
- The examples in these files are expected values for unit tests.
- Don't guess what isn't defined. Look under "Open" in the system's file, and then ask the owner.

## Which piece does what

- **Game client** (`../tomb-tale`): logs in with Keycloak ([ADR 0030](../adr/0030-the-game-is-a-public-client-with-offline-sessions-and-touches-only-its-own-data.md)), calls the platform through nginx and connects to the game server. Its token reaches only the player's own data.
- **[Game server](game-server.md)** (`../tomb-tale`): combat, enemies, drops and XP.
- **Platform** (this repo): accounts, progress, items, coins and purchases. The [README](../../README.md#project-status) says what each service is for.
- **Portal** (this repo): players see their own profile, and game masters also read players and purchases. The rest is a debug panel for `platform_admin` only, never used beside a live game server. It manages templates, sets, and dealers with their stands. An admin opens any character's inventory beside the stand of a dealer they pick, and trades by drag and drop.
- **Art** (`../tomb-tale-blender`): looks, names and the story.

## Where a new fact goes

| Kind of fact | Where it goes |
| --- | --- |
| Why we chose something that is costly to undo | a new [ADR](../adr/README.md) |
| How a system works, now or next | its one file here, with one link to the ADR |
| A number that inventory uses | `game-rules.yml`. The design file names the key, not the value |
| A combat number | the system's file, until the Unity project holds it as data, as `SkillDefinition` does |
| The fields of a message between the game server and the platform | the system's file |
| The fields of an endpoint, or of a message between two Java services | the DTO or payload class |
| A queue, a binding, a broker right | `definitions.json` and `add-users.sh` |
| A setting that differs per environment | `.env.example` |
| How to start, reset or look into something | `infrastructure/README.md` |
| A look, a name, the story, which creature stands where | `../tomb-tale-blender` |
| An open question | "Open", at the end of the system's file. The answer replaces it |
| In which order we build, and what waits | one line in the [pathway](pathway.md). How it will work goes in the system's file |
| That something is built | nowhere. The code shows it, and the root `README.md` says only Working, Partial or Planned |

**An ADR or a design file?** The ADR says what forced the choice, what we chose and what it costs. It names a field, a queue, an endpoint or a number only if that is the choice, and it is true as of its date. The design file says how it works, doesn't argue, and is true today.

**The check before a commit:** each design file in it got a different fact. If two say the same thing, keep one and link to it.

**If two places differ:** the design file wins over code and config. A new decision goes into the design file first, and then code and config follow it. Blender's docs win on looks, names and story.

**To keep the files small:**

- When a part is built, the same commit cuts what the code now says, such as columns, status codes and class names.
- Headings have names, not numbers. A pointer names the file and the heading, so a new section breaks nothing.

## Old names

Some migrations of service-inventory name files that are gone. Flyway's checksum covers comments, so they stay until the migrations are flattened. Other notes cite the old files by section.

| Old name | Now |
| --- | --- |
| `inventory-design.md` | [items](items.md), [economy](economy.md), and [town and dungeon](town-and-dungeon.md#the-dungeon-lock) for the dungeon lock |
| `stat-skill-system.md` | [levels](levels.md) (sections 3, 4 and 6), [combat](combat.md) (5, 8, 9, 10 and 14), [items](items.md) (7, 10.2, 11, 12 and 13.2), [natures](natures.md) (17) and the [pathway](pathway.md) (18). Each example of 16 is in the file it tests |
| `pathway.md` on templates and sets, `data-store-research.md` on stacks | [items](items.md) |
| `milestone-1-game-design-document.md` (GDD) | [town and dungeon](town-and-dungeon.md), [combat](combat.md) and [drops](drops.md) |
| `milestone-1-technical-design-document.md` (TDD) | [game server](game-server.md), [town and dungeon](town-and-dungeon.md) and [drops](drops.md) |
