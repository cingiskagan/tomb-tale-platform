# 40. A character's progress lives in service-player, and inventory keeps its levels

- **Date:** 2026-12-13
- **Status:** accepted
- **Amends:** [0038](0038-inventory-adds-up-the-equipments-stats.md)

## Context

The [stat, skill and item system](../design/stat-skill-system.md) gives each weapon type, skill and
passive its own XP and level, and the character level is the highest weapon level. The game server
decides combat but keeps no permanent data. Inventory must refuse an item above its wearer's level,
and it knows no level.

## Decision

We will keep every XP and level, and each character's passives and free slot, in service-player. The
game server holds the XP table. It reports XP and levels at a fixed interval and when a run ends or the
player leaves, each report with an id that counts once, and it saves a change of passives or free slot.
service-player publishes each change of a weapon level or the character level, and inventory keeps
those levels on `character_inventories` for its equip checks.

## Consequences

- A crash loses the XP since the last report.
- After a level-up, inventory refuses the newly allowed items until the report and the event arrive.
- The XP table and the base stats by level are game data, changed with a game server build. Stats by
  level no longer come from service-player, as 0038 expected: it gives the levels.
- service-player's one `level` and `experiencePoints` per character give way, with the admin endpoint
  that sets them.
