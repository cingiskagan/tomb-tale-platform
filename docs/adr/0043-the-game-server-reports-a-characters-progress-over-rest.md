# 43. The game server reports a character's progress over REST

- **Date:** 2026-12-16
- **Status:** superseded by [0044](0044-the-game-server-sends-what-it-must-not-lose-as-events-over-rabbitmq.md)

## Context

The game server keeps no permanent data, so it must hand a character's XP and levels to
service-player ([ADR 0040](0040-a-characters-progress-lives-in-service-player-and-inventory-keeps-its-levels.md)).
The [TDD](../design/milestone-1-technical-design-document.md) left REST or RabbitMQ open. The game
server's service-account token carries `roles` but no `public_id`, and `PlatformAuditorAware`
refused every write without one.

## Decision

We will take reports on `PUT /api/v1/players/{publicId}/characters/{characterPublicId}/progress`,
for `game_server` alone. A report carries the totals and a number the server raises; service-player
applies it under the character's lock only when the number is above `characters.last_report_number`,
and answers 204 either way. `PlatformAuditorAware` names `SystemActor.GAME_SERVER` for a token with
the `game_server` role and no `public_id`.

## Consequences

- The server already calls service-player with its own token, and a 204 tells it the report landed.
- A report carries totals, so the next one replaces a lost one.
- service-player must be up for a report to land. If it is down when the player leaves, the XP since
  the last applied report is lost.
- Every `game_server` write on the platform names one shared actor, not a person.
