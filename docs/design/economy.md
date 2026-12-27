# Economy

Coins, prices, dealers, purchases and the marketplace. `service-inventory` keeps the coins beside the items, so a trade is one transaction. The numbers are in `game-rules.yml`.

## What a new player gets

`player.created` only says that a player exists. What they get is up to each service that hears it ([ADR 0046](../adr/0046-inventory-dresses-a-new-character-and-the-beginner-set-is-a-coin-gift.md)):

- **Inventory** creates the character's row, once per character, with `starting-coins`, and equips `starting-outfit` in the same transaction.
- **Commerce** gives each new player one free `BEGINNER_SET` purchase, keyed by the player and `beginner_set`. It takes the saga like any other, and inventory pays it in coins, as `coin-gifts` says.

## Coins

- Coins belong to a character. Premium currency belongs to the player, and isn't built until the game uses it.
- Every change writes a history row in the same transaction, with the amount, the reason and a unique reference such as the trade's id. That covers buys, sells, drops, gifts and the starting coins.
- Prices and coins are `bigint`. A template costs at most a billion coins, so a red copy's price still fits.

## Prices

- A template has one price, for a gray copy. A copy's [rarity](items.md#rarity) multiplies it.
- Any dealer pays `sell-share-percent` of an item's price, rounded down to whole coins. So no route between dealers makes coins, and an item that no dealer sells still has a sell price. A read shows it as `sellPrice`, for the whole stack.

## Dealers

- A dealer has a stable `code`, such as `TOWN_BLACKSMITH`, because the Unity town places the NPC and finds its stand by that code. A dealer is retired, never deleted.
- A stand lists only what that dealer sells, in any rarity the item comes in. A bought copy rolls its lines like any other.
- A click on an NPC checks the player's [dungeon lock](town-and-dungeon.md#the-dungeon-lock), position and map in the client. Inventory checks only the lock, because it can't see the rest, and shopping from across town at fixed prices gains a cheater nothing. If a position starts to matter, the game server gives the client a short ticket after a valid click, and inventory asks for it.

### Safe trades

- A buy or a sell sent twice happens once. The client makes a trade id for each, the history row keeps it, and a repeat finds the first trade.
- A buy sends the price the player saw. If it changed since, inventory answers 409.
- Two buys at the same moment can't overdraw, because the [character lock](items.md#the-character-lock) makes the second one wait. The row's `@Version` and `CHECK (coins >= 0)` are the backups.

### Custom items, for tests

- An admin can put an item on a stand with a rarity and lines they choose. It never sells out, and every copy a player buys carries exactly those lines, so testers can try any case.
- It has as many lines as its rarity rolls. A line's quality is at least 0, and may pass 1, and so its stat's range, until that closes before the MVP's deployment. The portal shows the range beside each stat.
- `inventory.custom-stand-items.enabled` allows it. It is off by default, so production has none, and `.env.example` turns it on for the local stack. While it is off, the endpoint refuses and the portal hides the button.
- **Not built yet:** in production, a scheduled job puts random rare items on stands, through its own code, so the setting doesn't affect it.

## Purchases

- A purchase is a saga between commerce and inventory ([ADR 0027](../adr/0027-a-purchase-is-a-choreographed-saga-that-waits-in-pending.md)). It grants gray copies with no lines, or coins for a code in `coin-gifts`.
- It names only the player. Until a player can pick the character, inventory gives it to their only one, and refuses it when they have several. A player with no character yet is retried, and then the purchase waits in the DLQ.
- **Not built yet:** real-money payments and ad rewards, in commerce.

## The marketplace

**Not built yet.**

- It lives in `service-inventory`, so a sale is one transaction.
- A seller gives an NPC in town the item and a price. The item leaves the bag, and the NPC lists it to the other players who click it. A worn item can't be listed or traded.
- A player sees their own listings and can cancel one, which puts the item back in the bag, but can't buy one.
- The [dungeon lock](town-and-dungeon.md#the-dungeon-lock) blocks every action, so a player lists an item only from town.
- A listing is active, sold or cancelled. A buy or a cancel changes it only while it is active, in one conditional update, so it sells once, and the second caller hears "already sold".
- A sale changes two characters, so it takes both character locks, the smaller character id first. Every change that touches two characters does the same, party trades too, so two of them can't deadlock.

## Later

**Not built yet.**

- **The claim box**, before the first real-money product. A purchase no longer goes to the player's only character. It waits as an unclaimed grant, answered with `item.granted`, until the player claims it onto a character they own. The client and the portal list them.
  - Inventory keeps a row per player, from `player.created`, for the claim box and for premium currency. So a player with no character can still receive a grant.
  - A claim runs under the character lock, and one sent twice claims once.
  - A grant for a player inventory doesn't know yet is retried and then waits in the DLQ, never refused, because `purchase.created` can arrive before `player.created`.
  - `COMPLETED` then means that inventory holds the goods, not always a character's bag, so an ADR must amend 0027.
- **A refund or a chargeback** takes premium currency back, even after the player spent it. That must not fail, so the balance goes negative or the account locks.
- **Paid and free premium currency** stay apart, for example in each grant's record. Paid currency is unearned revenue until it is spent, and prepaid value under Japan's law.
