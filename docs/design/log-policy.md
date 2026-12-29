# Log policy

What the platform records, where each record lives, and what it never records.

Retention picks the store. A fact the platform must keep goes to the MongoDB collection `events`, which never expires. Operations output expires, so it stays out of MongoDB.

## Never recorded

- Secrets: access and refresh tokens, authorization codes, passwords, reset links, client secrets and connection strings ([OWASP](#sources)).
- Request and response bodies, because they carry secrets and personal data.
- Personal data in `events`. The collection never expires and its writer can only insert, so an erasure request finds nothing it can delete. Name a person by `publicId` only. Account deletion then removes the only link between that `publicId` and a person. A name that a player picks can identify them with no table, so no event carries one.

## Domain events

- `service-audit` stores every event of the three service exchanges in `events`, with the event id as `_id`, and only the data fields on the event type's allow-list ([ADR 0029](../adr/0029-service-audit-inserts-each-event-once-and-keeps-only-listed-fields.md)). A field that a producer adds later stays out until someone lists it.
- It is the only service that connects to MongoDB. MongoDB doesn't enforce that, so a review has to.
- The outbox keeps a published row for `OUTBOX_RETENTION`, so a replay rebuilds only the recent part of `events`. Beyond that, `events` is the only record of a fact, and its loss is permanent.
- ClickHouse would answer the analytical questions better, but it is no document store, and working with one is a goal of this project ([ADR 0026](../adr/0026-game-state-stays-in-postgres-and-mongodb-keeps-only-events.md)). Decide again when a query takes longer than you accept. The event schema is the asset and not the engine, and append-only data replays into another store in an afternoon.

## Keycloak events

- Keycloak stores user and admin events in its own database, and its admin console shows them.
- User events, such as logins and password resets, expire after 180 days (`eventsExpiration`), past the 120-day chargeback window. Admin events never expire, because a role grant is a security fact.
- `adminEventsDetailsEnabled` stays off. With it on, each admin event copies the whole changed object, with its user attributes and client configuration.

## Handed over

Better tools than MongoDB exist for these. The deployment picks them.

- **Container output.** Docker keeps it, rotated, until the container is recreated. The deployment ships it with Grafana Alloy to Loki, or to the target's own log service. Promtail reached end of life on 2026-03-02.
- **The nginx access log** stays in the container output. A 5xx also appears as an ERROR in the service log.
- **Metrics and traces.** Micrometer with OpenTelemetry records both and sends them nowhere yet ([ADR 0028](../adr/0028-micrometer-with-opentelemetry-traces-the-services-and-exports-nothing-yet.md)). Every service log line carries the trace id.

## Later

**Not built yet.**

- **A player's timeline** in the portal, read from `events` through `service-audit`. It needs a MongoDB user that can read, because the service's own can only insert.
- **Gameplay telemetry:** dungeon runs, levels, and where players stop. It waits for the Unity client and a question someone asks. It gets a collection of its own with a TTL or rollups, and ClickHouse once the volume grows.
- **Keycloak events in MongoDB.** If a timeline needs logins beside the domain events, an event listener next to `public-id-mapper` publishes them to RabbitMQ. It maps the Keycloak user id to `publicId` and drops `username`, which can be an email.
- **Admin changes to players.** A fraud case asks about a change by an admin or a game master. Today a changed weapon level reaches `events`, as `character.levels-changed`, but not who changed it. A change of XP, a skill or a passive leaves only a log line, which nothing keeps.
- **Dealers and their stands.** Their changes should reach audit as [catalog changes](items.md#the-catalog) do. A custom stand item is the change a fraud case asks about first.

## Looked at and scored

How reasonable each item is, out of 10.

| Item | Score | Reason |
| --- | --- | --- |
| IP address and user agent in Keycloak login events | 8 | An account-takeover case needs them, and the 180-day expiry limits the exposure. |
| Admin reads of player data | 5 | OWASP lists access to sensitive data as an event to record. But every portal list call is a read, and no reader exists yet. |
| Shipped Postgres ERROR lines | 4 | A unique violation prints the value in its DETAIL line, for example a display name. `log_error_verbosity = terse` drops that line. |
| Keycloak events in MongoDB now | 4 | Keycloak already stores them. Only a timeline that joins them to domain events needs the copy. |
| Container WARN and ERROR in MongoDB | 3 | No reader exists on a dev machine, and Loki fits logs better. `events` already gives the document-store practice. |
| Client crash reports in MongoDB | 3 | Anyone can write to the endpoint, and the client sets the timestamp. Sentry has a Unity SDK for this job. |
| nginx 401, 403 and 5xx in MongoDB | 2 | The service log already shows a 5xx, and scanners cause most 401s. |
| Metrics in MongoDB time-series collections | 2 | Prometheus is the tool for this. |
| IP address in `events` | 1 | It is personal data with no expiry and no deletion. |

## Sources

- [OWASP Logging Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html)
- [Keycloak `RealmEventsConfigRepresentation` 26.8.0](https://www.keycloak.org/docs-api/26.8.0/javadocs/org/keycloak/representations/idm/RealmEventsConfigRepresentation.html)
- [Keycloak extensions, including a RabbitMQ event listener](https://www.keycloak.org/extensions)
- [Grafana: Promtail merges into Alloy](https://grafana.com/blog/grafana-loki-3-4-standardized-storage-config-sizing-guidance-and-promtail-merging-into-alloy/)
