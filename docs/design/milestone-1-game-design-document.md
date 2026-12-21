---
description: Game design for Milestone 1, the first playable game, a town and then a dungeon run.
---

# Tomb Tale Online RPG: Milestone 1 Game Design Document

Milestone 1 is the first playable game. Players meet in a town, form a party of up to 5, and clear a dungeon. It is built in two steps, the town and then the dungeon ([pathway](pathway.md)).

Skills, levels, items and drops follow the [stat, skill and item system](stat-skill-system.md). Quests, the economy and trading come in later milestones.

## 1. Town

- A town copy holds 20 players. When every copy is full, a new copy opens.
- A player who logs in appears at the town's spawn point as their character, with the character's name over its head.
- Players move with the touch joystick on Android and the keyboard on Steam, and see every other player in their copy move.
- Enemies stand on the town map, before the dungeons exist, and players fight them together. Where they stand is open.
- A dead enemy gives each player who hit it coins, and sometimes an item only that player sees. The item shows its name and its rarity's colour on the ground, and its stats once it is grabbed.
- A player who leaves the game leaves the town.

## 2. Dungeon

### 2.1 The Run

- A party of 1 to 5 players leaves the town for a dungeon copy of its own. How a party forms is open.
- The first dungeon has one fixed layout. Later, every run gets a generated layout of rooms and corridors.
- **Win:** every enemy is dead. **Loss:** every player is dead. Either way, the party returns to the town.
- Drops work as on the town map: coins go into the player's inventory at the kill, and an item when the player grabs it.
- A player who logs in again, on any device, returns to the dungeon if it still runs, otherwise to the town.

### 2.2 Resource System

The Resource System handles numerical pools that gate character existence and actions.

- **Health Points (HP)**
  - **Generation**: Heal, a staff skill, restores HP in combat. Out of combat, HP regenerates: 5 seconds after combat ends, 5% of `MaxHP` per second, so a full refill takes 20 seconds. Healing potions are Milestone 2.
  - **Combat**: A character is in combat while any monster targets them or a member of their group, and leaves it when none does. Taking or dealing damage alone doesn't decide it, so backing off a few steps doesn't start regeneration. A dead character doesn't regenerate.
  - **Consumption**: Reduced when hit by an enemy attack.
  - **Limits**: Capped at `MaxHP`. If `CurrentHP <= 0`, the entity enters the `[Death]` state.
- **Stamina / Action Points (AP)**
  - **Generation**: Passive regeneration per server tick, at the character's stamina regeneration.
  - **Consumption**: Each skill costs its own amount of Stamina, and the basic attack costs none.
  - **Limits**: Capped at `MaxStamina`. Cannot initiate an attack if `CurrentStamina < AttackCost`.
  - **Name**: Stamina is the only pool, whatever the weapon.

### 2.3 Spawning System

- **Players** spawn at the layout's player spawn points. A player at 0 HP despawns until the run ends.
- **Enemies** spawn at the layout's enemy spawn points, all at once when the run starts. There is no wave manager yet.

### 2.4 AI Behavior System

All NPCs (monsters) use a simplified Finite State Machine (FSM) executed on the authoritative server.

- **State 1: Idle**: Enemy stands at spawn point. Looks for targets within an Aggro Radius.
- **State 2: Chase**: If a player enters the Aggro Radius, the enemy paths directly toward the player.
- **State 3: Attack**: If the player is within the enemy's `AttackRange`, standard movement stops, and the monster executes an attack.
- **State 4: Death**: Triggered when `HP <= 0`. Plays death animation, disables collision, and despawns after a set timer.

### 2.5 Combat System

- **Hit Detection**:
  - Uses simple collision forms (server-side boxes or capsules).
  - A strike opens a hitbox in front of the attacker for an active window, set in seconds rather than by the animation.
  - If a defender's hurtbox intersects the hitbox, a hit is registered.
- **Damage Calculation**: the formula of the [stat, skill and item system](stat-skill-system.md), Section 14. Armor takes a share of the damage, and the MVP has only raw damage.
- **Hit Reactions**:
  - Applying damage must interrupt the defender's movement slightly (Hit Stun) to provide physical feedback to the players.
