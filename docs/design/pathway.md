# Pathway

The order of work. How each system works is in [its file](README.md), and what runs today is in the [README](../../README.md#project-status).

## Order

1. **The town:** players meet, see each other move, and fight enemies together. Enemies and drops start here, before the dungeon.
2. **The dungeon:** a party clears a dungeon copy of its own.
3. **[`service-dungeon`](town-and-dungeon.md#layouts)**, the one planned service that is left, makes the dungeons' layouts.
4. **The later milestones.**

## Milestone 1: the town and the dungeon

The first playable game, and the MVP.

- **Sessions:** login, [town copies](town-and-dungeon.md), parties and dungeon copies
- **[Combat](combat.md):** resources, enemies, hits and spawning
- **[Drops](drops.md)**
- **[Skills and levels](levels.md)**
- **UI:** login, the HUD and combat feedback

## Milestone 2: a rewarding loop

- **Timers:** resets and live operations cycles
- **Inventory limits:** storage and capacity
- **Potions**

## Milestone 3: the meta-game

- **Quests:** objectives, progression tasks and rewards
- **Economy:** coin flow, prices and sinks
- **Trading:** [the marketplace](economy.md#the-marketplace), and trades between party members
- **Social:** friends, chat and groups

## Milestone 4: decide again

- **Crafting:** combining materials into items. It distracts from the combat loop, and drops are easier to balance.
- **Exploration:** discovering secrets. It matters less if dungeons are fast combat runs.

## After the MVP

- [Natures](natures.md), and an item line for "nature power"
- A choice of armor class at level 10. Light armor moves faster, for example +3% movement speed per piece and +12% with four, and heavy armor has more armor. A medium class may join them. Sets: Wolf Pelt (light) and Lamellar (heavy). The details are open.
- Gems and runes. The scope is open until after play testing.
- Other kinds of healing
- Spells of their own, such as freeze, and non-staff skills in the free slot
- Whirlwind and new weapon skills
- New weapon types, two-handed melee among them, and new item tiers
- More item stats: attack speed, cooldown reduction, gold find, HP regeneration and movement speed
- Stamina stats in Power
- If needed, Power as a small multiplier on XP, at most ±20%
- Item ranks
- Bans. A ban disables the Keycloak user, and a live token still lasts until it expires. A partial ban needs a status in the game.
