# CLAUDE.md

Coins and premium currency belong to service-inventory, not service-commerce.

## Other Folders

Owner's rule (2026-11-25): each `tomb-tale*` folder has its own `CLAUDE.md`, and a session changes code only in its own folder. From here, in `../tomb-tale` (the Unity game and the game server) and `../tomb-tale-blender` (3D assets), never change code, config, assets or any other file that is not a doc. When something is needed there, ask the owner first, then leave a backlog or task note in that folder's docs.

## Commands

Build Java from the repository root, and keep `-am`, which builds `platform-commons` too.

```bash
# One module as CI runs it: tests, coverage, Checkstyle and PMD
./mvnw -pl service-player -am clean verify

# Checkstyle and PMD only
./mvnw -pl service-player -am verify -DskipTests

# One test class, or one method with CharacterServiceTest#method
./mvnw -pl service-player -am test -Dtest=CharacterServiceTest -Dsurefire.failIfNoSpecifiedTests=false

# Before a PR, or one part with --scope general or --scope <module>. Only CI checks JSON,
# Dockerfiles, secrets and infrastructure code
./scripts/pre-pr-tests.sh

# Run locally: the stack first, then all four services, or only the ones named
(cd infrastructure && docker compose up -d)
./scripts/run-all-local.sh player inventory
```

The single-test command also passes when no test matches, so check its `Tests run` count.

## Java

- Copy the sibling service's layering and patterns when adding anything new.
- An entity extends `BaseEntity` and takes `@SuperBuilder`, `@Getter` and `@Setter` instead of `@Builder` and `@Data`. Controllers and DTOs use `publicId`, never `id`.
- A Postgres write needs an author, or it is refused with a 403. A consumer or job writes inside `SystemActor.run`, and its transaction starts inside `run` too, because Hibernate asks for the author at the commit.
- Flyway owns the schema, and Hibernate only validates it.
- No logic goes in `config/`, `dto/` or `mapper/`, because coverage skips them. The skip list is in each `pom.xml` and in `codecov.yml`, and the two change together.
- Guard an endpoint with a `RoleConstants` rule, such as `@PreAuthorize(RoleConstants.IS_ADMIN)`. A new controller prefix needs its `location` in `infrastructure/nginx.conf`.
- Name a new queue `<service>.<name>` and declare it in `infrastructure/rabbitmq/definitions.json`, never in Java, with its binding, its `.dlq` and its dead-letter policy.
- List a new event type's fields in service-audit's `EventAllowList`, or the event waits in the DLQ.
- A test that checks a trace needs `@AutoConfigureTracing`, because tests turn tracing off.

Before changing nginx, Keycloak, RabbitMQ or the databases, read `infrastructure/README.md`.

## Docs

`docs/design/README.md` lists one file per game system, and says where each kind of fact goes. Before you change a system, read its file, and update that file in the same commit. Write each fact once, and link to it from anywhere else.

## Conventions

- A commit message is at most 10 lines: a subject, a blank line, and up to eight lines of body. Trailers do not count. Longer reasoning belongs in an ADR of at most 30 lines (`docs/adr/README.md`).
- An ADR is true as of its date: names in it may be out of date, but its decision holds unless its status links to a newer record.
