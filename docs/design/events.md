# Events

The shape of every event on RabbitMQ, and the rules for a new one. What an event means is in its system's file. The exchanges, queues and rights are in `infrastructure/rabbitmq/`.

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

- The producer makes `eventId` once, in the transaction that records the fact, and a retry reuses it. Audit stores it as the document's id, so a redelivery writes nothing new ([ADR 0029](../adr/0029-service-audit-inserts-each-event-once-and-keeps-only-listed-fields.md)).
- `eventType` is also the routing key on the producer's exchange.
- `occurredAt` is when the fact happened, not when the message reached the broker.
- `data` belongs to the event type.

## Rules

- Name a fact in the past tense. `player.created` is a fact. `player.grant-starter-pack` would be an order, and it would move an economy rule into a service that can't see the economy.
- `player.created` carries the player and the first character, because they commit together ([ADR 0012](../adr/0012-a-player-is-created-with-a-character-in-one-transaction.md)). A `character.created` of its own waits for the second character.
- Payloads carry `publicId` values, never Keycloak's user id ([ADR 0014](../adr/0014-player-publicid-is-the-cross-service-identifier.md)).
- A published field can't be withdrawn, so add one only for a consumer that needs it.
- Publish the facts another service acts on. Combat hits and page views are telemetry for the log pipeline.
- Within a version, only add optional fields. A field that goes or changes its meaning needs `player.created.v2`, published beside v1 until the last consumer moves. Until the first deployment a version changes in place, because no running consumer depends on it.
- The outbox delivers at least once. Deduplicate on a natural key with a unique constraint, not on a table of seen event ids.

## From the game server

**Not built yet** in the Unity project. The platform already reads `character.progress-reported` ([levels](levels.md#progress-reports)) and `drop.collected` ([drops](drops.md#the-messages)).

- The game server has no database, so it has no outbox. What it must not lose goes to `game.events` with publisher confirms, and the broker is its outbox ([ADR 0044](../adr/0044-the-game-server-sends-what-it-must-not-lose-as-events-over-rabbitmq.md)). It keeps each message until the broker confirms it, and waits for the confirms before it shuts down.
- The envelope is the one above, with `producer` `game-server`. A message is persistent JSON with content type `application/json` and no Spring type headers.
- Later, after there are real players: a local file that keeps each fact until the broker confirms it and sends what is left at the next start. Then a crash loses only what never reached the file. It is optional.
