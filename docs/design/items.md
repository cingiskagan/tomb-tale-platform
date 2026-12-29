# Items

What an item is, what it rolls, how a character wears it, and where it lies in the bag. `service-inventory` keeps all of it. Prices and dealers are in [economy](economy.md), and drops in [drops](drops.md).

## Templates and copies

- A **template** defines an item: name, icon, `assetKey`, item type, minimum level, base stats, price, a weapon type if it is a weapon, and the set it belongs to, if any.
- A **copy** is what a character owns: a template, a rarity and the bonus lines it rolled.
- A copy's final stats are the template's base stats plus its lines. Every read works them out and nothing stores them, so a changed template or range reaches every copy with no migration.
- Base stats and set bonuses are whole numbers from 0 to 10000, so no total overflows.
- Copies stack only if they share the template and the rarity and have no bonus. New ones first fill a stack that has room, up to the template's maximum. An empty stack is deleted.
- Equipment never stacks, and today every item type is equipment. Later types, such as potions, can.

## The catalog

Flyway owns the shape of `item_templates`, not its rows. Templates are content, and an admin creates, edits and retires them in the portal, one at a time.

- **A code never changes.** Purchases, other services and the client's assets name a template by its `code`, such as `SWORD_IRON`, never by `publicId`. A set has a code too.
- **An edit names the version it started from.** If the template changed since, the answer is 409.
- **A template is retired, never deleted.** It stops dropping and leaves the dealers' stands, but the copies players own still work. It also stays in its set, so a retired piece still counts.
- **Every create, edit and retire is an event**, sets included, so audit keeps the balance history ([ADR 0035](../adr/0035-a-catalog-change-is-an-event-that-carries-the-whole-template-or-set.md)).
- **The template comes first**, before the client release that carries its asset, and creating it never checks what clients hold. The server refuses every operation on a `code` that has no template.
- Copying the whole catalog to a new environment waits. The copy would match by `code`, because UUIDs differ between environments.

## Icons and assets

- A template has one icon and one `name`, and the portal and the game both show them. When translations come, the platform adds a name per language.
- Icons are in a Postgres table of their own, served with a long cache time. The URL carries the image's hash, so a client keeps its copy until the icon changes.
- An upload must be PNG or WebP, checked by the file's bytes and not its name, and stay under `inventory.icons.max-size`. An SVG can carry script, and the API shares its origin with Keycloak.
- A client that can't load an icon shows a generic one.

**Not built yet:** what `assetKey` is for. The game finds its models by `code` today.

- `assetKey` is the Addressables address of the template's asset, because artists move files and the address stays.
- A client with no asset for a template shows a gray, generic object that the player can't use. When that isn't acceptable, the platform forces a client update.
- A check in Unity's CI reads the templates. It fails the build for an asset that no template uses, because the template comes first. A template with no asset is only a warning.

## Rarity

| Rarity | Bonus lines | Price |
| --- | --- | --- |
| Gray | 0 | ×1 |
| Green | 1 | ×3 |
| Blue | 2 | ×9 |
| Purple | 3 | ×27 |
| Orange | 4 | ×81 |
| Red | 5 | ×243 |

- Every rarity can drop in the MVP.
- Within a tier, an item gets stronger only through its rarity. There are no item ranks.
- Jewelry is never gray, because it has no base stats. Inventory refuses a gray amulet or ring, and the portal's stand editor warns before an admin picks one.

## Bonus lines

An item can carry seven stats: `DAMAGE`, `CRIT_CHANCE`, `CRIT_DAMAGE`, `ARMOR`, `MAX_HP`, `MAX_STAMINA` and `STAMINA_REGENERATION`. Inventory refuses any other. `game-rules.yml` says which of them each kind of item rolls (`pools`) and what a line is worth.

- Each line draws any stat of the pool, all with the same chance. A stat can repeat, so a lucky red weapon can roll crit chance five times. Each roll stays a line of its own, and the final stats add them up. The [crit cap](combat.md#a-characters-stats) keeps that in check.
- A line stores its quality, a random number from 0 to 1, and not its value.
- Lines add flat values. A percentage of a stat, such as +10% armor, comes only from a [passive](combat.md#passives).

What a line is worth depends on where `game-rules.yml` lists its stat:

```text
In ranges:     value = min + quality × (max − min)

In references: reference = start + step × (item level − 1), rounded
               value     = reference × (band min + quality × (band max − band min))
```

- The item level is the template's minimum level, from 1 to 100.
- The band is `scaling-band-percent` divided by 100, so 10 counts as 0.10.
- Every value is rounded to a whole number, halves up, and is at least 1, so every line adds something.

**Example**, a damage line on `KNIFE_BRONZE`, item level 6. The reference is 21, which is also the knife's base damage.

| Quality | Value | Line |
| --- | --- | --- |
| 0 | 21 × 0.10 = 2.1 | +2 |
| 0.5 | 21 × 0.20 = 4.2 | +4 |
| 1 | 21 × 0.30 = 6.3 | +6 |

## The MVP's items

Every item type has two tiers: tier 1 for levels 1 to 5, and tier 2 for levels 6 to 10.

| Item | Tier 1 | Tier 2 |
| --- | --- | --- |
| One-handed melee | `CLUB_WOOD`: level 1, damage 8 | `KNIFE_BRONZE`: level 6, damage 21 |
| Staff | `STAFF_WOOD`: level 1, damage 8 | `STAFF_STONE`: level 6, damage 21 |
| Shield | `SHIELD_WOOD`: level 1, 4 armor | `SHIELD_ROUND`: level 6, 8 armor |
| Amulet | `AMULET_BONE`: level 1 | `AMULET_COPPER`: level 6 |
| Ring | `RING_HORN`: level 1 | `RING_COPPER`: level 6 |
| Head, chest, hands, feet | `RAGGED_SET` | `LEATHER_SET` |

- Tier 0 is one worn-out robe for the chest, `SMOCK_HEMP`: level 1, in no set.
- The two weapon types are `ONE_HANDED_MELEE` and `STAFF`, which is two-handed. Two-handed melee, such as `AXE_BRONZE`, stays hidden until it has skills and a type of its own.
- Names and looks are in `../tomb-tale-blender/docs/town-and-starter-items.md`, and the names players see for the weapon types in `tomb-tale-style.md` beside it.
- The game's `tools/seed-platform-items.py` puts these items into the local platform's database. Their models are in the art project's catalogue, `../tomb-tale-blender/docs/catalog.json`.

### Sets

| Set | Levels of chest, feet, hands, head | Each piece | 2 pieces | 3 pieces | 4 pieces |
| --- | --- | --- | --- | --- | --- |
| `RAGGED_SET` | 2, 3, 4, 5 | 3 armor, 5 HP | +10 max HP | +10 max stamina | +1 stamina regeneration |
| `LEATHER_SET` | 7, 8, 9, 10 | 7 armor, 12 HP | +20 max HP | +15 max stamina | +2 stamina regeneration |

- Bonuses add up, so four pieces give all three.
- Two copies of one template count once.
- A shield belongs to no set. Both sets are neutral, neither light nor heavy.
- The client must count sets by the same rule, to show what a change would do. So a read carries each owned set with its three bonuses.

**Example**, for inventory and the client: with 3 Ragged pieces and the Leather chest armor, the Ragged bonuses for 2 and 3 pieces count (+10 max HP, +10 max stamina), and the one for 4 doesn't.

## Equipping

A character has nine slots: main hand (any weapon), off hand (shield), head (helmet), chest (armor), hands (gloves), feet (boots), neck (amulet) and two for rings. Neck and rings show no model on the character, only an icon.

Equipping is one transaction under the [character lock](#the-character-lock), so two taps at once can't both pass the checks:

1. The item belongs to the character and is in the bag.
2. The slot takes the item's type (else 400), and the character has the level the item needs (else 409 "Level Too Low"). A weapon checks its own weapon type's level, and any other item the character level.
3. An item already in the slot goes back to the bag.
4. A two-handed weapon also sends the off-hand item to the bag, and a shield sends a two-handed weapon there.
5. After the commit, inventory tells the game server.

Buys, grants and bag moves skip the level check, so an item can wait in the bag. Nothing comes off when a level falls later. Where inventory gets the levels is in [levels](levels.md#inventorys-copy).

### Telling the game server

- When an equip or unequip changes something, inventory sends `inventory.changed` v1 on `item.events` through its outbox, with `characterPublicId`, `playerPublicId` and `equipmentStats`. So the server never relies on the client to report a change, and equipment may change during a run too.
- `equipmentStats` is every worn item's final stats plus the set bonuses reached. Every read carries it too ([ADR 0038](../adr/0038-inventory-adds-up-the-equipments-stats.md)). [Combat](combat.md#a-characters-stats) starts from them.
- How the server listens and reads is in [game server](game-server.md#a-characters-equipment).

## The bag

- Every bag item has a cell, one number from 0, so the client chooses how many columns to draw. A cell holds one item or one stack, and a worn item has none.
- A new item or stack takes the lowest free cell. An item that leaves a slot takes the cell of the item that replaces it, or else the lowest free cell.
- An unequip or a dealer buy may name the cell the item was dropped on. The item takes it if it is free, and the lowest free cell if not, with no swap. A move swaps with the item that is there.
- A sort fills the lowest cells: by type, then rarity from the highest, then name.
- Slots and cells are unique, checked at the commit, so a swap doesn't collide halfway.
- `game-rules.bag-cells` is the bag's size. A move stays inside it, so a client can't scatter items.

**Not built yet:** the size as a limit. Then every path that adds an item needs an answer for a full bag: drops, purchases, dealer buys, unequipping and party trades.

## The character lock

- Inventory keeps one row per character, `character_inventories`, with only what it needs: the character's and the owner's `publicId`, the coins, the [levels](levels.md#inventorys-copy) and the [dungeon lock](town-and-dungeon.md#the-dungeon-lock). Names stay in service-player.
- It fills the row from `player.created`, because its database user has no rights in service-player's schema ([ADR 0006](../adr/0006-one-postgres-schema-and-user-per-service.md)). The row is how it knows who owns a character.
- Every change to a character's inventory first locks that row with `SELECT … FOR UPDATE`. A second change waits until the first commits, then reads its result.
- The lock guards rules that span several rows, or a row that doesn't exist yet: a two-handed weapon and a shield, the lowest free cell, the coins. That works only because every write path takes it first: the portal, the game client, drops and purchases.
- Taking the lock writes nothing. The row's version moves only when its coins or its levels do.

## Who may change an inventory

- The game client calls inventory directly with its own token, for its own character ([ADR 0031](../adr/0031-the-game-acts-on-its-own-characters-inventory-directly.md)). Inventory checks the owner, the price and the balance itself.
- One set of endpoints, with the character in the path, serves every caller: `player` for their own character, `platform_admin` for any, and `game_server` only to read.
- An item's effect inside the world, such as a potion's, goes through the game server, because the effect happens there.
- In production, the portal warns an admin before they change a player's inventory.

## Open

- **A `curve` in the reference** (owner, 2026-12-19): `start + step × (level − 1) ^ curve`, where 1 is linear and 1.05 rises more at high levels. Base HP and the armor formula are linear too, so it means balancing base stats, armor, weapon damage and monsters together.
- Whether gray equipment may stack after all.
- Which credentials Unity's CI uses to read the templates.
