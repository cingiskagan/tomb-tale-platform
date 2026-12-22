# Event schema

Read this before Commit E1. It fixes the shape of every published event.

## The envelope

```json
{
  "eventId": "8b1f0c4e-2a77-4f2e-9a2c-6d0f1b3c5e21",
  "eventType": "player.created",
  "eventVersion": 1,
  "occurredAt": "2026-09-23T10:15:30Z",
  "producer": "service-player",
  "data": {
    "playerPublicId": "3c9a6f10-0b44-4c8e-8f37-1d2a9c7b5e60",
    "characterPublicId": "77d2b381-5e19-4a6d-9c03-2f8ab41d7e55"
  }
}
```

Five envelope fields, plus a `data` object owned by the event type. The
producer creates `eventId` once, in the transaction that records the fact,
and a retry reuses it. `service-audit` stores it as `_id`, so a redelivery
writes nothing new ([ADR 0029](../adr/0029-service-audit-inserts-each-event-once-and-keeps-only-listed-fields.md)).
`eventType` is the routing key on the producer's exchange, such as
`player.events`. `occurredAt` records the moment the fact happened, not the
moment the publisher reached the broker.

## Rules

- Name a fact in the past tense. `player.created` is a fact, while
  `player.grant-starter-pack` is an order that moves an economy rule into the
  service that cannot see the economy.
- One event carries the player and the first character, because they commit
  together
  ([ADR 0012](../adr/0012-a-player-is-created-with-a-character-in-one-transaction.md)).
  A separate `character.created` waits for the second character.
- Payloads carry `publicId` values, never Keycloak's user id
  ([ADR 0014](../adr/0014-player-publicid-is-the-cross-service-identifier.md)).
  A published field cannot be withdrawn, so add a field only for a consumer
  that needs it.
- Publish the facts another service acts on. Combat hits and page views are
  telemetry for the log pipeline.
- Inside a version, only add optional fields. A field that disappears or
  changes meaning needs `player.created.v2`, published beside v1 until the last
  consumer moves. Until the first deployment, a version changes in place,
  because no running consumer depends on it.
- The outbox delivers at least once. Deduplicate on a natural key with a unique
  constraint, not on a table of seen event ids.

## Who gives what a new player starts with

The event says a player exists, and the reward is consumer policy.
`service-inventory` gives each new character the
[starting coins](inventory-design.md#coins) and the outfit in
`game-rules.starting-outfit`, worn from the start, in the transaction that
creates it. `service-commerce` gives each new player one free `BEGINNER_SET`
purchase, keyed by the player and `beginner_set`, which takes the saga like
any other. Inventory pays it as a coin gift from `game-rules.coin-gifts`
([ADR 0046](../adr/0046-inventory-dresses-a-new-character-and-the-beginner-set-is-a-coin-gift.md)).

## Character levels

`service-player` publishes `character.levels-changed` on `player.events` when
a weapon level or the character level changes, a new weapon type's first row
included. `data` carries `characterPublicId`, `playerPublicId`, `weaponLevels`
(each weapon type with a row, by code, to its level), `characterLevel` and
`version`. The version rises at every applied report and admin edit, under the
character's lock, so a consumer keeps an event only if its version beats the
one it holds ([stat and skill system](stat-skill-system.md)).

`service-inventory` reads them from `inventory.character-levels-changed`, as
`INVENTORY_LEVELS_EVENT_CONSUMER`, under the character's row lock. It keeps the
levels and the version on `character_inventories` only if the version is newer
than its copy's. An event for a character it doesn't know yet is retried, then
waits in `inventory.character-levels-changed.dlq`.

## Progress reports

The game server publishes `character.progress-reported` v1 on `game.events`,
with publisher confirms, so the broker is its outbox
([ADR 0044](../adr/0044-the-game-server-sends-what-it-must-not-lose-as-events-over-rabbitmq.md)).
The envelope is the one above, with `producer` `game-server`. Each message is
persistent JSON with content type `application/json` and no Spring type
headers. `data` carries `playerPublicId`, `characterPublicId`, `sessionId` (a
UUID the server makes when the player joins), `reportNumber` (from 1, rising
within the session) and `gains`, a list of
`{kind, code, experiencePoints, level}`. `experiencePoints` is the XP gained
since the join, never falling within the session, and `level` the level the
server holds now. Each report lists every row of the session's earlier ones,
so the newest holds all their gains.

`service-player` reads them from `player.progress-reported`. It adds each
row's difference from the session's previous report, keeps the higher level,
and ignores a number the session has applied, so two sessions' gains both land
in any order and a repeat changes nothing. A broken report, one that leaves out
a row its session reported, or one for a character it never made, goes to
`player.progress-reported.dlq` at once.
`service-audit` does not bind `game.events`: reports are gameplay data, and
`character.levels-changed` records every level change.

## Drops

The game server publishes `drop.collected` v1 on `game.events`, in the same
envelope and with the same confirms as a progress report ([ADR 0047](../adr/0047-the-game-server-rolls-a-drop-and-inventory-makes-the-item-when-it-is-grabbed.md)).
`data` carries `dropId` (a UUID the server makes, the same in every repeat),
`characterPublicId`, and one of two things:

- `coins`, sent when the enemy dies, from 1 to `game-rules.drops.max-coins`
- `itemCode` and `rarity`, sent when the player grabs the item

`service-inventory` reads them from `inventory.drop-collected`. It pays the
coins, or makes the item with new bonus lines in the lowest free cell, once
per `dropId`. A drop that breaks a rule goes to
`inventory.drop-collected.dlq` at once, and one for a character inventory
doesn't know goes there after its retries.

It answers an item, never coins, with `drop.granted` v1 on `item.events`:
`dropId`, `characterPublicId`, `itemPublicId`, `itemCode` and `rarity`. A
repeat gets the same `eventId` and data. The item's stats are in the inventory
read. Each game server binds the key to its own queue, beside
`inventory.changed`, and ignores the characters it doesn't have.

An answer is lost if the game server's queue is gone when inventory sends it.
So a server with no answer after a few seconds sends the item again with the
same `dropId`, a few times at most, and gets the first answer.
