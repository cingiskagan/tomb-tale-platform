# Inventory design

The inventory phase's decisions as of 2026-11-03. The other design documents give the general picture and point here, and where they differ, this document wins. Only the [stat, skill and item system](stat-skill-system.md) wins over it, on stats, damage, set bonuses and levels. The item model, with templates, instances and sets, is in the [pathway](pathway.md#1-inventory).

## Scope

- **The portal, in this repo:** a debug panel for `platform_admin` only, never used beside a live game server. It manages item templates, each with an image, and NPC dealers with the items on their stands. An admin opens any character's inventory beside the stand of a dealer they pick, with no separate general shop, and trades by drag and drop.
- **The Unity project:** the game's inventory screen. It needs only the platform, so it can start once inventory answers a read. Only showing new equipment to other players waits for the town.

## Decided

### Who calls inventory

- The game client calls `service-inventory` directly with its own token, for its own character: it reads the inventory, changes equipment and trades with dealers. Inventory checks the price, the balance and the owner itself.
- The game token reaches many platform endpoints, not only `/players/me`.
- The game server reads inventory and grants drops: it rolls them with `game-rules.drops`, and inventory rolls the bonus when an item is grabbed ([ADR 0047](../adr/0047-the-game-server-rolls-a-drop-and-inventory-makes-the-item-when-it-is-grabbed.md)). Only the game server grants from play ([ADR 0030](../adr/0030-the-game-is-a-public-client-with-offline-sessions-and-touches-only-its-own-data.md)), and the client acts on its own character directly ([ADR 0031](../adr/0031-the-game-acts-on-its-own-characters-inventory-directly.md)).
- An item effect inside the world, like a potion in Milestone 2, goes through the game server, because the effect happens there.
- One set of endpoints, with the character in the path, serves every caller: `platform_admin` for any character, `player` for its own, and `game_server` for reads and grants.
- Equipment may change during a run too. When a player's equipment changes, inventory informs the game server, which updates the player's stats, so the server never relies on the client to report a change.
- Inventory informs it with `inventory.changed`, carrying the character, its owner and the equipment's stats, through its outbox and RabbitMQ, on a queue each server instance declares for itself ([ADR 0039](../adr/0039-the-game-server-reads-inventory-changed-from-its-own-queue.md)). The server reads the outfit over REST, so a repeated or late event does no harm, as long as it keeps one read in flight per character: an event that arrives during a read marks the character, and a new read starts when that one ends, so an older answer never lands last.
- Until the event arrives, combat uses the stats the server read last. The outbox publishes every 5 seconds, so that usually lasts a few seconds, and while RabbitMQ is down it lasts until RabbitMQ is back. The outbox delivers at least once, but only to a queue that exists: an instance's queue goes when its connection drops, and events sent meanwhile are lost. So on every connect, the first and each reconnect, the server binds its queue and starts consuming first, then reads the inventory of every player it has; a change made during those reads waits in the queue and causes one more read.
- RabbitMQ's .NET client must work in the IL2CPP server build, and a short test before the town step checks it. If it doesn't, the server asks inventory for its players' equipment every few seconds instead.

### The dungeon lock

- A player in a dungeon holds a dungeon lock. It lives on the `character_inventories` row as a lease: the run's id and the time it lasts until. Other services read it through inventory's API.
- The game server sets it when a run starts, renews it for the party every 30 seconds and clears it when the run ends. If the server crashes, the renewals stop and the lock ends within about two minutes.
- A renewal or a clear names its run, and inventory ignores one for another run, so one game server can't end a lock another server holds. Inventory sets the end time from its own clock.
- Marketplace actions check the lock under the character lock, so a run can't start between the check and the action.
- Inside a dungeon, party members may trade items with each other, because the party is isolated from the outer world. Both characters must hold the lock for the same run, so a server can't trade between two dungeons.
- The lock blocks what crosses the dungeon's border: the dealer, the marketplace, and any later stash or transfer. Equips and bag moves stay open to the player, because items only move within the character.
- `platform_admin` changes nothing while the lock is on. In production, the portal warns an admin before they change a player's inventory.

### NPCs and the marketplace

- Clicking an NPC checks the player's dungeon lock, position and map, such as the town.
- Inventory refuses a dealer trade while the dungeon lock is on. Position and map are checked by the client only, because inventory can't see them, and shopping from across town at fixed prices gains a cheater nothing. If a position starts to matter, the game server gives the client a short ticket after a valid click, and inventory asks for it.
- Each dealer has a stable `code`, such as `TOWN_BLACKSMITH`, because the Unity town places the NPC and finds its stand by that code. A dealer is retired, never deleted.
- The marketplace (Milestone 3) lives in `service-inventory`, beside the items and coins, so a sale is one transaction.
- A seller gives an NPC the item and a price. The item leaves the seller's bag, and the NPC lists it to the other players who click it.
- Every marketplace action checks the lock, so a player lists an item only from town.
- A player sees their own listings and can cancel one, which puts the item back in the bag, but can't buy one.
- A listing is active, sold or cancelled. A buy or a cancel changes it only while it is active, in one conditional update, so a listing sells once and the second caller hears "already sold".
- A sale changes two characters, so it takes both character locks. Every change that touches two characters, party trades too, takes them in the same order, the smaller character id first, so two such changes can't deadlock.

### Ownership

- A character owns its items and its coins. Only premium currency belongs to the player, and it waits until the game uses it.
- Inventory keeps a `character_inventories` table, one row per character with only what inventory needs: the character's `publicId`, its owner's `publicId`, its coins, a `version`, and a copy of the levels its equip checks need: `weapon_levels` (weapon type code to level, a missing code is level 1), `character_level` and `levels_version`, set from `character.levels-changed`. Names stay in service-player ([ADR 0040](../adr/0040-a-characters-progress-lives-in-service-player-and-inventory-keeps-its-levels.md)).
- Inventory fills it from `player.created`, because its database user has no rights in service-player's schema ([ADR 0006](../adr/0006-one-postgres-schema-and-user-per-service.md)). The row lets inventory check that a player owns the character they call for.
- An item row points at its character's row with a foreign key. A purchase names only the player. Until the player can pick the character that claims it, inventory gives it to the player's only character and refuses it when the player has none or several.

### The character lock

- Every change to a character's inventory first locks its `character_inventories` row with `SELECT … FOR UPDATE`. A second change for the same character waits until the first commits, then reads its result.
- The lock doesn't touch `item_instances`. It guards them because every change takes it first. That matters for rules that span several rows, or a row that doesn't exist yet: a two-handed weapon and a shield, the lowest free cell, the coins.
- Taking the lock writes nothing, so the row's version moves only when its coins do.
- One method takes the lock, and every write path goes through it: the portal, the game client, the game server's drops and the purchase consumer.

### Items

- An item instance has a `rarity` and a `bonus`, the lines it rolled, as JSON. The rarities, from lowest to highest, are gray, green, blue, purple, orange and red.
- Each rarity adds one bonus line: gray rolls none, green 1, blue 2, purple 3, orange 4 and red 5.
- Copies stack only when they share the template and the rarity and have no bonus.
- Every template has an `item_type`, such as helmet, so equipping can check that an item fits its slot. It also has a minimum level, and a weapon template a weapon type ([stat design](stat-skill-system.md#132-changes-in-service-inventory)).
- Item sets are in this phase, with bonuses for 2, 3 and 4 pieces that add up ([stat, skill and item system](stat-skill-system.md), Section 11).
- A retired template stays in its set, so an owned copy still counts and retiring a piece never takes a bonus away.

### Icons and names

- Each template has one icon and one `name`, and the portal and Unity both show them. When translations come, the platform adds a name per language.
- Inventory stores the icons in Postgres, in a table of their own, and serves them with a long cache time. An icon's URL carries the image's hash, so a client keeps its copy until the icon changes.
- An upload must be PNG or WebP, checked by the file's bytes rather than its name, and stay under a size limit. An SVG can carry script, and the API shares its origin with Keycloak.
- A client that can't load an icon shows a generic one.

### Damage types

The MVP has one damage type, raw damage. Natures, with their weaknesses and resistances, come after it ([stat, skill and item system](stat-skill-system.md), Section 17).

### Bonus stats

- A bonus rolls from the seven stats of the [stat, skill and item system](stat-skill-system.md) (Section 10.2), each item type from its pool.
- Each line draws any stat of the pool, so a stat can roll more than once, and a lucky red weapon can roll critical chance five times. Each roll stays a line of its own, and the item's final stats add a stat's lines up.
- A bonus stores one line per roll with its quality, such as `[{"stat": "DAMAGE", "quality": 0.42}, {"stat": "DAMAGE", "quality": 0.9}]`, and inventory refuses a stat it doesn't know. A read turns each quality into a whole value (Section 12 there).
- Attack speed, cooldown reduction, gold find, HP regeneration and movement speed wait for later milestones.

### Equipment

- A nullable `equipment_slot` on `item_instances` holds an equipped item's slot. A unique constraint on character and slot refuses two items in one slot, and empty slots never collide, because a Postgres unique constraint ignores empty values.
- A character has nine slots. Neck and rings show no model on the character, only an icon.

| Slot | Takes |
| --- | --- |
| Main hand | one-handed or two-handed weapon |
| Off hand | shield |
| Head | helmet |
| Chest | armor |
| Hands | gloves |
| Feet | boots |
| Neck | amulet |
| Ring 1, ring 2 | ring |

Equipping runs in one transaction under the character lock, so two taps at once can't both pass the checks:

1. The item belongs to the character and is in the bag.
2. The slot takes the item's type (else 400), and the character has the level the item needs (else 409 "Level Too Low"). A weapon checks its weapon type's level, and any other item the character level. Buys, grants and bag moves skip this check, so an item can wait in the bag. Nothing comes off when a level falls later.
3. An item already in the slot goes back to the bag.
4. A two-handed weapon also sends the off-hand item to the bag, and a shield sends a two-handed weapon to the bag.
5. After the commit, inventory informs the game server.

### Bag

- Every item in the bag has a `bag_position`, its cell in the grid, and an equipped item has none. A cell holds one item or one stack.
- The position is one number, not a row and a column, so the client chooses how many columns to draw.
- A new item or stack takes the lowest free cell. An item that leaves a slot takes the cell of the item that replaces it, or else the lowest free cell.
- An unequip or a dealer buy may name the cell the item was dropped on. The item takes it if it is free, and the lowest free cell if not, with no swap.
- A sort moves every bag item into the lowest cells: by type, then rarity from the highest, then name.
- The character lock keeps two changes at once from taking the same cell.
- Both unique constraints, on the slot and on the cell, are checked at the commit, so a swap of two items doesn't collide halfway.
- The bag has no limit yet. When Milestone 2 adds one, every path that adds an item needs an answer for a full bag: drops, purchases, dealer buys, unequipping and party trades.
- `game-rules.bag-cells` sets the bag's size ([ADR 0041](../adr/0041-game-rules-live-in-a-committed-game-rules-yml-not-in-env.md)). A move already stays inside it, so a client can't scatter items, and Milestone 2 makes it that limit.

### Prices

- One price per template, at most a billion coins, so a red copy's price still fits a `bigint`. A dealer's stand only lists the items that dealer sells.
- A stand can sell any rarity but a gray amulet or ring, which inventory refuses and the stand editor warns about. A bought item rolls its rarity's bonuses from its item type's pool, like any other.
- To test bonuses, an admin puts a custom item on a stand, with a rarity and a bonus they choose. It never sells out, and every copy a player buys carries exactly that bonus, so testers can try any scenario. The bonus has as many lines as the rarity rolls. A line's quality is at least 0 and may pass 1, and so its stat's range, until that closes before the MVP's deployment. The value a line adds is at least 1, and the portal shows the range beside each stat.
- In production, admins don't add rare items. A setting, `inventory.custom-stand-items.enabled`, is off by default, and `.env.example` turns it on for the local stack. While it's off, the endpoint refuses the action and the portal hides the button.
- A scheduled job puts random rare items on stands in production, through its own code, so the setting doesn't affect it.
- Each rarity triples the price: green costs 3 times gray, blue 9, purple 27, orange 81 and red 243.
- Selling to any dealer pays a fixed share of the item's price, `game-rules.sell-share-percent`, rounded down to whole coins. So no route between dealers makes coins, and an item that no dealer sells still has a sell price. Each item in a read carries it as `sellPrice`, for the whole stack.

### Coins

- A character's coins are a count on its `character_inventories` row.
- Inventory creates that row when `player.created` arrives, once per character, so a redelivered event adds nothing. The same transaction equips the starting outfit ([ADR 0046](../adr/0046-inventory-dresses-a-new-character-and-the-beginner-set-is-a-coin-gift.md)).
- Every new character starts with 100000 coins. The amount is a setting, lowered before the game is published.
- A purchase of a code in `game-rules.coin-gifts` pays coins instead of items, under the purchase's id. Commerce's `BEGINNER_SET` gives each new player 1000.
- Every coin change also writes a history row in the same transaction, with the amount, the reason and a unique reference such as the trade id. That covers buys, sells, drops, gifts and the starting coins.
- Prices and counts are `bigint`, because a red item costs 243 times its template's price.

### Trade safety

- A buy sent twice charges once. The client makes a trade id for each buy, and the history row stores it under a unique constraint, so a repeated request finds the first trade.
- The buy sends the price the player saw. If the price changed since, inventory answers 409.
- Two buys at the same moment can't overdraw, because the character lock makes the second one wait. The row's `@Version` and `CHECK (coins >= 0)` are the backups.
