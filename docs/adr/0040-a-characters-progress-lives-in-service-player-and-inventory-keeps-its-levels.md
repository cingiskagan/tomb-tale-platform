# 40. A character's progress lives in service-player, and inventory keeps its levels

- **Date:** 2026-12-13
- **Status:** amended by [0044](0044-the-game-server-sends-what-it-must-not-lose-as-events-over-rabbitmq.md)
- **Amends:** [0038](0038-inventory-adds-up-the-equipments-stats.md)

## Context

The [stat, skill and item system](../design/stat-skill-system.md) gives each weapon type, skill and
passive its own XP and level, and the character level is the highest weapon level. The game server
decides combat but keeps no permanent data. Inventory must refuse an item above its wearer's level,
and it knows no level.

## Decision

We will keep every XP and level, and each character's passives and free slot, in service-player. The
game server holds the XP table, saves a change of passives or free slot, and reports the character's
totals at a fixed interval and when a run ends or the player leaves, numbering each report higher.
service-player applies only a higher number and publishes each level change with a version it raises,
and inventory keeps the newest levels on `character_inventories` for its equip checks.

## Consequences

- A crash loses the XP since the last report, and a repeat or a late report changes nothing.
- After a level-up, inventory refuses the newly allowed items until the report and the event arrive.
- The next report overwrites an admin's change to a character in play, so admins edit offline ones.
- The XP table and the base stats by level are game data, changed with a game server build.
- Two of 0038's statements change: service-player gives levels, not stats by level, and a set adds
  its bonuses at 2, 3 and 4 pieces, not only when complete.
- service-player's one `level` and `experiencePoints` give way, and the admin endpoint sets the levels.
