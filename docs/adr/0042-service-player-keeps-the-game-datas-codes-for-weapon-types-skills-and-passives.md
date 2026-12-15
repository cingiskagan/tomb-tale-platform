# 42. service-player keeps the game data's codes for weapon types, skills and passives

- **Date:** 2026-12-16
- **Status:** accepted

## Context

[ADR 0040](0040-a-characters-progress-lives-in-service-player-and-inventory-keeps-its-levels.md)
gives each weapon type, skill and passive its own XP and level in service-player. Skills and
passives are game data in the Unity project, and the game will add more of them. If service-player
knew each one, every new skill would wait for a platform release.

## Decision

We will store a character's progress in `character_progress`, one row per kind and code. The kind
is the `ProgressKind` enum (`WEAPON_TYPE`, `SKILL`, `PASSIVE`); the code is whatever the game data
names, such as `STAFF` or `IRON_BODY`, checked only against `^[A-Z][A-Z0-9_]{0,63}$`. A code with
no row is at level 1 with no XP.

## Consequences

- A new skill or passive needs no platform change.
- A misspelt code from the game server makes a stray row that nothing refuses.
- A weapon type's code must equal the name in inventory's `WeaponType`, or its equip check will
  never find the level.
- The platform cannot check what a character has unlocked. The game server does.
