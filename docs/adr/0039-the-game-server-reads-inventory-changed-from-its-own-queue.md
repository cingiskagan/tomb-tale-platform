# 39. The game server reads inventory.changed from its own queue

- **Date:** 2026-12-01
- **Status:** accepted

## Context

The town's server must hear when a player's equipment changes, without the client's word. It
is a Unity process, not a Spring service, so it shares no code with the platform's consumers.

## Decision

We will publish `inventory.changed` on `item.events` through inventory's outbox whenever an equip
or unequip changes something. It carries `characterPublicId`, `playerPublicId` and the
`equipmentStats` of [0038](0038-inventory-adds-up-the-equipments-stats.md). Each game server
instance declares an exclusive queue, `game-server.<instance id>`, binds it to that key and reads
it. `add-game-server-user.sh` lets the user `game_server` do only that.

## Consequences

- The game server needs a RabbitMQ client and a route to the broker; Phase G decides that route.
- The queue goes with its connection, so nothing piles up, and events sent while it is gone are
  lost: on every connect, the server reads the inventory of each player it has.
- Every instance gets every character's events and ignores the rest. Routing by the server that
  holds the character waits for a second instance.
- Bag moves, trades and grants send nothing, because they change neither outfit nor stats. A
  template or set edit sends nothing either; the server sees it at the next read.
- Audit keeps every one forever, as the log policy keeps every event.
