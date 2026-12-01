# 39. The game server reads inventory.changed from its own queue

- **Date:** 2026-12-01
- **Status:** accepted

## Context

The town's server must hear when a player's equipment changes, without the client's word. It
is a Unity process, not a Spring service, so it shares no code with the platform's consumers.

## Decision

We will publish `inventory.changed` on `item.events` through inventory's outbox whenever an equip
or unequip changes something. It carries `characterPublicId`, `playerPublicId` and the
`equipmentStats` of [0038](0038-inventory-adds-up-the-equipments-stats.md). The broker
definitions bind it to `game-server.inventory-changed`, which drops messages after 10 minutes,
and `add-game-server-user.sh` gives the user `game_server` read on that queue alone.

## Consequences

- The game server needs a RabbitMQ client and a route to the broker; Phase G decides that route.
- It consumes the queue and never declares it, or the arguments disagree and the broker refuses.
- Bag moves, trades and grants send nothing, because they change neither outfit nor stats.
- A template or set edit changes the stats of every wearer but sends nothing; the server sees it
  at the next read.
- Audit keeps every one forever, as the log policy keeps every event.
