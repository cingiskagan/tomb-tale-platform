# Architecture Decision Records

This directory holds the record of *why* the platform is built the way it is.

An Architecture Decision Record (ADR) is a short document about one decision. It
says what forced a choice, what we chose, and what that choice now costs. The
format is Michael Nygard's, and it is deliberately small. An ADR is a page, not
a design document.

`docs/design/` describes where the project is going. These records describe how
it got to where it is.

## The format

Every record has the same five parts. Start from `0000-template.md`.

- **Title** — a short phrase naming the decision, written as a statement.
- **Status** — `proposed`, `accepted`, `amended by NNNN`,
  `superseded by NNNN`, or `deprecated`.
- **Context** — what forced a choice: the pressure, the constraint, the thing
  that was broken. Write it without saying what you decided.
- **Decision** — what we chose, stated actively. "We will ..."
- **Consequences** — what is true now because of the choice. Both what it buys
  and what it costs. A record that lists no costs is usually not finished.

## The rules

**A decision is append-only.** Once a record is accepted, what it decided never
changes. Reality changing is not a reason to edit a record. It is a reason to
write the next one. Shortening the wording is the one edit to the content that
is allowed, because the decision, the date, the status and the links come
through it unchanged. Records 0001 to 0019 were cut that way on 2026-09-21, and
none of them changed its mind. The rule below adds the one other edit a record
ever takes: a status that becomes `superseded by NNNN` or `amended by NNNN`.

**A changed decision gets a new record.** Set the old one's status to
`superseded by NNNN` and link forward to it. The new record links back. That
chain is the history of the project, and it is why a record stays in the
directory even after it turns out to be wrong. Records 0004 and 0008 are the
worked example.

**A record changed in part is amended, not superseded.** Its status becomes
`amended by NNNN`, since the rest still holds and a reader needs both records.
If NNNN does not say what it changed, a few words after the link do. Records
0030 and 0031 are the worked example.

**Numbers are sequential and never reused.** They are identifiers, not
priorities.

**Write one when the choice would be expensive to reverse**, or when the next
person would reasonably ask "why is it like this?". Data ownership, boundaries
between services, the identity model, and the shape of the build all qualify. A
choice you would happily redo in an afternoon does not.

**A record is at most 30 lines.** A record nobody reads is worse than one that
left something out. Cut the Context to the pressure itself, state the Decision
as a rule, and keep Consequences to short bullets naming real costs. Detail that
does not fit belongs in the commit message that carried the change.

## A note on these records

Records 0001 to 0011 were written on 2026-09-08, after the fact. The dates are
the dates of the decisions, not of the writing. Records 0004 to 0009 are
reconstructed from commit messages that argued the case at the time, and each
one names the commit it came from. Records 0010 and 0011 are reconstructed from
the working notes that recorded those decisions when they were made. Records 0001
to 0003 are reconstructed from the code alone, so their Context is the honest
reasoning behind the shape of the code rather than a transcript of a discussion.

## Index

Sorted by the date of the decision. Numbers are assignment order, so they are not
in sequence here — a record written later can describe an earlier choice.

| # | Decision | Date | Status |
| --- | --- | --- | --- |
| [0001](0001-one-repository-for-the-whole-platform.md) | One repository for the whole platform | 2026-03-12 | accepted |
| [0002](0002-zitadel-is-the-only-identity-provider.md) | Zitadel is the only identity provider | 2026-03-12 | superseded by [0024](0024-keycloak-replaces-zitadel-and-mints-the-publicid.md) |
| [0003](0003-public-uuid-separate-from-the-database-key.md) | A public UUID separate from the database key | 2026-06-30 | accepted |
| [0010](0010-integration-tests-are-the-default.md) | Integration tests are the default | 2026-07-10 | accepted |
| [0011](0011-purchases-are-an-admin-tool-for-now.md) | Purchases are an admin tool, so `playerId` stays in the body | 2026-08-12 | accepted |
| [0004](0004-pin-pmd-to-the-version-megalinter-ships.md) | Pin PMD to the version MegaLinter ships | 2026-08-24 | superseded by [0008](0008-the-maven-build-is-the-only-java-linter.md) |
| [0005](0005-flyway-owns-the-schema.md) | Flyway owns the schema | 2026-08-26 | accepted |
| [0006](0006-one-postgres-schema-and-user-per-service.md) | One Postgres schema and user per service | 2026-08-29 | accepted |
| [0007](0007-testcontainers-instead-of-mocked-repositories.md) | Testcontainers instead of mocked repositories | 2026-08-31 | accepted |
| [0008](0008-the-maven-build-is-the-only-java-linter.md) | The Maven build is the only Java linter | 2026-09-07 | accepted |
| [0009](0009-jacoco-measures-everything-we-write.md) | Jacoco measures everything we write | 2026-09-07 | accepted |
| [0012](0012-a-player-is-created-with-a-character-in-one-transaction.md) | A player is created with a character, in one transaction | 2026-09-09 | accepted |
| [0013](0013-every-entity-carries-the-same-six-fields.md) | Every entity carries the same six fields | 2026-09-11 | accepted |
| [0014](0014-player-publicid-is-the-cross-service-identifier.md) | `Player.publicId` is the cross-service player identifier | 2026-09-11 | accepted |
| [0015](0015-one-error-envelope-rfc-9457.md) | One error envelope, and it is RFC 9457 | 2026-09-14 | accepted |
| [0016](0016-lists-answer-with-a-paged-envelope.md) | Lists answer with a paged envelope of our own | 2026-09-17 | accepted |
| [0017](0017-an-api-field-is-named-after-the-field-behind-it.md) | An API field is named after the field behind it | 2026-09-17 | accepted |
| [0018](0018-zitadel-provisions-players-and-me-is-the-fallback.md) | Zitadel provisions players, and `/me` is the fallback that complains | 2026-09-17 | superseded by [0024](0024-keycloak-replaces-zitadel-and-mints-the-publicid.md) |
| [0019](0019-zitadel-configuration-is-code.md) | Zitadel configuration is code | 2026-09-18 | superseded by [0024](0024-keycloak-replaces-zitadel-and-mints-the-publicid.md) |
| [0020](0020-the-portal-reads-its-configuration-at-runtime.md) | The portal reads its configuration at runtime | 2026-09-19 | amended by [0024](0024-keycloak-replaces-zitadel-and-mints-the-publicid.md) |
| [0021](0021-api-belongs-to-the-platform-not-zitadel.md) | `/api` belongs to the platform, not to Zitadel | 2026-09-28 | superseded by [0025](0025-nginx-replaces-traefik.md) |
| [0022](0022-separate-services-not-a-modular-monolith.md) | Separate services, not a modular monolith | 2026-09-28 | accepted |
| [0023](0023-the-player-publicid-travels-in-the-access-token.md) | The player's `publicId` travels in the access token | 2026-10-01 | superseded by [0024](0024-keycloak-replaces-zitadel-and-mints-the-publicid.md) |
| [0024](0024-keycloak-replaces-zitadel-and-mints-the-publicid.md) | Keycloak replaces Zitadel, and it mints the player's `publicId` | 2026-10-06 | accepted |
| [0025](0025-nginx-replaces-traefik.md) | nginx replaces Traefik, and `/api` still belongs to the platform | 2026-10-06 | accepted |
| [0026](0026-game-state-stays-in-postgres-and-mongodb-keeps-only-events.md) | Game state stays in Postgres, and MongoDB keeps only `events` | 2026-10-11 | accepted |
| [0027](0027-a-purchase-is-a-choreographed-saga-that-waits-in-pending.md) | A purchase is a choreographed saga that waits in `PENDING` | 2026-10-13 | amended by [0046](0046-inventory-dresses-a-new-character-and-the-beginner-set-is-a-coin-gift.md) |
| [0028](0028-micrometer-with-opentelemetry-traces-the-services-and-exports-nothing-yet.md) | Micrometer with OpenTelemetry traces the services, and exports nothing yet | 2026-10-16 | accepted |
| [0029](0029-service-audit-inserts-each-event-once-and-keeps-only-listed-fields.md) | service-audit inserts each event once, and keeps only listed fields | 2026-10-16 | accepted |
| [0030](0030-the-game-is-a-public-client-with-offline-sessions-and-touches-only-its-own-data.md) | The game is a public client with offline sessions, and touches only its own data | 2026-10-27 | amended by [0031](0031-the-game-acts-on-its-own-characters-inventory-directly.md) |
| [0031](0031-the-game-acts-on-its-own-characters-inventory-directly.md) | The game acts on its own character's inventory directly | 2026-11-02 | accepted |
| [0032](0032-a-stand-is-found-by-its-dealers-code.md) | A stand is found by its dealer's code | 2026-11-12 | accepted |
| [0033](0033-the-portal-drops-late-answers-and-a-change-reloads-what-it-touched.md) | The portal drops late answers, and a change reloads what it touched | 2026-11-16 | amended by [0037](0037-a-change-covers-the-portal-until-no-call-is-left.md) |
| [0034](0034-every-api-call-shows-loading-and-a-change-blocks-the-next.md) | Every API call shows loading, and a change blocks the next | 2026-11-16 | superseded by [0037](0037-a-change-covers-the-portal-until-no-call-is-left.md) |
| [0035](0035-a-catalog-change-is-an-event-that-carries-the-whole-template-or-set.md) | A catalog change is an event that carries the whole template or set | 2026-11-17 | accepted |
| [0036](0036-the-portal-uses-angular-material-not-primeng.md) | The portal uses Angular Material, not PrimeNG | 2026-11-19 | accepted |
| [0037](0037-a-change-covers-the-portal-until-no-call-is-left.md) | A change covers the portal until no call is left | 2026-11-21 | accepted |
| [0038](0038-inventory-adds-up-the-equipments-stats.md) | Inventory adds up the equipment's stats | 2026-12-01 | amended by [0040](0040-a-characters-progress-lives-in-service-player-and-inventory-keeps-its-levels.md) |
| [0039](0039-the-game-server-reads-inventory-changed-from-its-own-queue.md) | The game server reads inventory.changed from its own queue | 2026-12-01 | accepted |
| [0040](0040-a-characters-progress-lives-in-service-player-and-inventory-keeps-its-levels.md) | A character's progress lives in service-player, and inventory keeps its levels | 2026-12-13 | amended by [0044](0044-the-game-server-sends-what-it-must-not-lose-as-events-over-rabbitmq.md) |
| [0041](0041-game-rules-live-in-a-committed-game-rules-yml-not-in-env.md) | Game rules live in a committed game-rules.yml, not in .env | 2026-12-13 | accepted |
| [0042](0042-service-player-keeps-the-game-datas-codes-for-weapon-types-skills-and-passives.md) | service-player keeps the game data's codes for weapon types, skills and passives | 2026-12-16 | accepted |
| [0043](0043-the-game-server-reports-a-characters-progress-over-rest.md) | The game server reports a character's progress over REST | 2026-12-16 | superseded by [0044](0044-the-game-server-sends-what-it-must-not-lose-as-events-over-rabbitmq.md) |
| [0044](0044-the-game-server-sends-what-it-must-not-lose-as-events-over-rabbitmq.md) | The game server sends what it must not lose as events over RabbitMQ | 2026-12-16 | accepted |
| [0045](0045-each-service-signs-in-to-rabbitmq-as-its-own-user.md) | Each service signs in to RabbitMQ as its own user | 2026-12-18 | accepted |
| [0046](0046-inventory-dresses-a-new-character-and-the-beginner-set-is-a-coin-gift.md) | Inventory dresses a new character, and the beginner set is a coin gift | 2026-12-21 | accepted |
| [0047](0047-the-game-server-rolls-a-drop-and-inventory-makes-the-item-when-it-is-grabbed.md) | The game server rolls a drop, and inventory makes the item when it is grabbed | 2026-12-22 | accepted |
