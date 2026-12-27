# Drops

What a dead enemy gives the players who hit it. Why it works this way: [ADR 0047](../adr/0047-the-game-server-rolls-a-drop-and-inventory-makes-the-item-when-it-is-grabbed.md).

**Not built yet:** the game server's half, so the roll, the item on the ground, the grab, the resend and what happens when a player leaves. Inventory's half is built.

## What the player sees

- A dead enemy gives coins, and sometimes one item, to each player who hit it. Each player gets a roll of their own.
- Coins arrive at once.
- An item stays on the ground until its player grabs it, with no time limit. Only that player sees it. It shows its name in its rarity's colour, and its stats only after the grab.
- Drops work the same on the town map and in a dungeon.

## The roll

The numbers are in `game-rules.drops`. The game server reads them at start, with the items that can drop, from `GET /api/v1/inventory/drop-rules`.

- **Coins:** the monster's level × a number from `coins-per-level`, rounded.
- **Item:** `item-chance-percent` decides if one drops. The server picks it evenly from the enemy's list, which is data in the Unity project.
- **Rarity:** `rarity-percent` picks it. A rarity below the item's lowest one becomes that one, for [jewelry](items.md#rarity).
- **Grab:** the server checks that the player is near enough. Inventory then rolls the bonus lines and puts the item in the lowest free cell, even past the bag's size.

## The messages

Both use the envelope and the rules in [events](events.md).

| Event | Sent | `data` |
| --- | --- | --- |
| `drop.collected` v1 on `game.events` | by the game server: coins at the kill, an item at the grab | `dropId`, `characterPublicId`, then `coins`, or for an item `itemCode` and `rarity` |
| `drop.granted` v1 on `item.events` | by inventory, when the item is in the bag | `dropId`, `characterPublicId`, `itemPublicId`, `itemCode`, `rarity` |

- The server makes one `dropId` per drop, a UUID, and keeps it in every resend. A repeat adds nothing.
- A repeated item gets its first answer again, with the same `eventId`, so audit stores it once.
- Coins, from 1 to `max-coins`, get no answer. The server shows them itself.
- Each game server binds `drop.granted` to its own queue, beside `inventory.changed`, and ignores the characters it doesn't have.
- The answer carries no stats. They come with the next inventory read.

## When something goes wrong

- **No answer after a few seconds:** the server sends the item again, a few times at most. An answer is lost if the server's queue was gone when inventory sent it.
- **A drop that breaks a rule** goes to `inventory.drop-collected.dlq` at once, for example a retired item or more than `max-coins`. A drop for a character inventory doesn't know goes there after its retries. Neither gets an answer.
- **A player who leaves the game or loses the connection** keeps their orange and red items: the server sends them as if the player had grabbed them, wherever they lie. Their other items on the ground are lost (owner, 2026-12-27).
- **A crash** loses every item on the ground, and what the broker hasn't confirmed.

## Open

- The rates are a first guess. Tune them once enemies exist.
- What happens to the items on the ground when a dungeon run ends. A win comes with the last enemy's death, and the party returns to the town.
