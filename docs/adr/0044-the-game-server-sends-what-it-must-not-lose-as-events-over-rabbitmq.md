# 44. The game server sends what it must not lose as events over RabbitMQ

- **Date:** 2026-12-16
- **Status:** accepted
- **Supersedes:** [0043](0043-the-game-server-reports-a-characters-progress-over-rest.md)
- **Amends:** [0040](0040-a-characters-progress-lives-in-service-player-and-inventory-keeps-its-levels.md)

## Context

The game server has no database, so it has no outbox: over REST, a report made while service-player is down,
as at every deploy, lives only in its memory. A broker's confirm means queued, not applied, so a report can
still wait when the player joins again and the server reads a stale total.

## Decision

We will have the game server publish `character.progress-reported` on `game.events` with confirms, the broker
being its outbox. A report carries a `sessionId` made at join, a `reportNumber` rising within the session, and
each row's XP gained since the join with its level now. service-player adds the difference from the session's
previous report under the character's lock and keeps the higher level, so two sessions' gains both land in any
order, and it ignores a number it has applied. Drops and run reports follow this rule when they are built. The
loadout save stays REST, and `PlatformAuditorAware` still names `SystemActor.GAME_SERVER` for it.

## Consequences

- A platform deploy loses nothing; a crash loses only what the broker hasn't confirmed. A repeat changes nothing.
- A broken report waits in `player.progress-reported.dlq`, and the server never hears of it.
- One `progress_sessions` row per join. A future pruning must outlast the oldest DLQ message, or a replayed
  report counts twice.
- An admin's XP edit survives play, but a level lowered during play can come back.
- Audit keeps the level changes through `character.levels-changed`, not the reports, which are gameplay data.
