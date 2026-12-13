# 38. Inventory adds up the equipment's stats

- **Date:** 2026-12-01
- **Status:** amended by [0040](0040-a-characters-progress-lives-in-service-player-and-inventory-keeps-its-levels.md)

## Context

Combat needs health, damage and armour for `max(1, base × multiplier − armor)`. The inventory
read has each item's `finalStats` and the full sets' bonuses, but nobody adds them up, and the
game server must not take the client's word for them. service-player has level and experience,
and no stats by level yet.

## Decision

We will have service-inventory add up a character's equipment: every equipped item's final
stats plus every full set's bonus, as `equipmentStats` in each read and in `inventory.changed`.
The game server adds them to the character's own stats. Until service-player defines stats by
level, it uses its own base values.

## Consequences

- One place computes the totals, from the templates as they are now, so the game, the portal and
  the server never disagree on what a sword adds.
- A new kind of bonus, such as a percentage, changes inventory and the server's formula together.
- Stats by level come later from service-player, and the server adds two sources, not one.
