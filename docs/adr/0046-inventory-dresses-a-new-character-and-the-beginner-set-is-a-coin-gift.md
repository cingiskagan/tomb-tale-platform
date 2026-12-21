# 46. Inventory dresses a new character, and the beginner set is a coin gift

- **Date:** 2026-12-21
- **Status:** accepted

## Context

Commerce saved a free, completed `BEGINNER_SET` purchase per player, and nothing turned it into items. A purchase
is the player's and lands in the bag, while each new character must start wearing the Root Club and the Sackcloth
Smock. The outfit is per character, like the starting coins that inventory writes when it creates the character.

## Decision

We will have inventory equip `game-rules.starting-outfit` in the transaction that creates the character, each
code as a gray copy with no lines in the first free slot that takes it. The beginner set stays a purchase, now
`PENDING` with its `purchase.created` like any other. Inventory pays coins for a code in `game-rules.coin-gifts`,
1000 for `BEGINNER_SET`, instead of items. This amends
[0027](0027-a-purchase-is-a-choreographed-saga-that-waits-in-pending.md), where the beginner set skipped the saga.

## Consequences

- A redelivered `player.created` or `purchase.created` adds nothing: the character, the key `beginner_set` and
  the purchase's coin history row are each unique.
- An outfit code the catalog lacks or has retired, or that a new character can't wear, is skipped with a warning.
- The beginner set can reach inventory before the character does, so a purchase for a player with no character is
  retried, then waits in the DLQ, where it was cancelled before. A mistyped player in the portal now stays `PENDING`.
- Commerce keeps a gift path for later rewards, and a new gift is a line in `game-rules.yml`.
