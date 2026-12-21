# 47. The game server rolls a drop, and inventory makes the item when it is grabbed

- **Date:** 2026-12-22
- **Status:** accepted

## Context

Enemies must drop coins and items. Only the game server knows that an enemy died and who hit it, and only inventory
makes items and holds coins. An item lies on the ground with its name and its rarity's colour, and shows its stats
only once a player grabs it. `item.granted` completes a purchase in commerce, so it can't answer a drop.

## Decision

We will have the game server roll coins, an item and its rarity when an enemy dies, once for each player who hit it.
The rates are `game-rules.drops`, and the server reads them, with the items that can drop, from
`GET /api/v1/inventory/drop-rules`. It publishes `drop.collected` on `game.events`, with coins at the kill and with an
item at the grab, each under its own `dropId`. Inventory rolls the bonus lines at the grab, and answers an item with
`drop.granted` once the broker confirms it. This follows
[0044](0044-the-game-server-sends-what-it-must-not-lose-as-events-over-rabbitmq.md).

## Consequences

- A repeat changes nothing: `item_drops` holds each item's `dropId`, and `coin_history` holds each coin drop's.
- Items on the ground live only in the game server's memory, so a crash or a player leaving loses them.
- Inventory trusts the rarity it is sent, so a broken game server can hand out red items. `max-coins` caps coins.
- A broken drop waits in `inventory.drop-collected.dlq`, as does one whose template was retired before the grab.
  The server gets no answer to it.
- Which enemy drops which item stays in the Unity project, so a new item needs a change there to drop.
- Coins get no answer and no audit event. `coin_history` is their only record.
