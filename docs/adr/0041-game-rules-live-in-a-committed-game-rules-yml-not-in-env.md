# 41. Game rules live in a committed game-rules.yml, not in .env

- **Date:** 2026-12-13
- **Status:** accepted

## Context

Inventory reads its game numbers, the starting coins, the bag's cells and the dealers' sell share,
from `.env`, beside ports and passwords. The [stat, skill and item system](../design/stat-skill-system.md)
adds what each pool rolls, a range for each fixed stat and a formula for each stat that scales with
the item level, which an env file would flatten into dozens of keys. A line stores its quality, so a
changed range retunes every item players own.

## Decision

We will keep inventory's game numbers in `service-inventory/src/main/resources/game-rules.yml`,
committed and imported by `application.yml`, under a `game-rules` prefix bound to one
`@ConfigurationProperties` class that startup validates. Stat and pool names stay in the code and
key the file. `.env` keeps secrets and what differs per environment, such as the custom stand
items switch.

## Consequences

- A balance change is a pull request, reviewed and kept in the history.
- A range whose min passes its max, a stat with neither a range nor a formula or a stat the code
  doesn't know stops the service at startup, before it rolls a bad item.
- A changed value needs a new build. An environment variable still overrides one, for a test server.
- `.env.example` loses `INVENTORY_STARTING_COINS`, `INVENTORY_BAG_CELLS` and
  `INVENTORY_SELL_SHARE_PERCENT`. The starting coins stay high for tests until the MVP's deployment.
