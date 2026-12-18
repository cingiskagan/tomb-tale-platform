# Tomb Tale Platform

> [!WARNING]
> This repository is open source only until the MVP stage. After that, new work is
> no longer published here. What is already published keeps its [MIT License](LICENSE).
> The Unity game client and server, and the art, are already closed source.

## Overview

Tomb Tale Platform is the monorepo for the "Tomb Tale Online RPG" services. This repository contains the platform microservices, the frontend web portal, and the shared infrastructure dependencies required to run the game ecosystem locally.

### Project Structure

- `frontend-portal/`: The Angular-based web portal for users.
- `service-commerce/`: Spring Boot Java microservice handling purchases and payments.
- `service-inventory/`: Spring Boot Java microservice for the item catalog and the items players hold.
- `service-audit/`: Spring Boot Java microservice that keeps every domain event in MongoDB.
- `service-player/`: Spring Boot Java microservice handling player accounts and their characters' progress.
- `platform-commons/`: The Java code every service shares, such as the base entity and the outbox.
- `infrastructure/`: Docker Compose configurations and initialization scripts for local databases and auth providers.
- `scripts/`: Shared platform automation and CI/CD scripts.

## Project Status

The inventory and the first town work: players log in, meet in a town and
manage their items. Next, equipping checks a character's level, item lines scale
with the item level, and a new character starts dressed. Dungeons come after
that ([development pathway](docs/design/pathway.md)). Nothing is deployed
anywhere yet — everything below runs locally against the Docker Compose stack.

| Component | State | What works today |
| --- | --- | --- |
| `service-player` | Working | `POST /players/me` creates a player and their first character, and reads your own profile; `PATCH` updates it. Lists players with filtering, sorting and paging, and a player's characters (admin and game master). Keeps each character's level and XP per weapon type, skill and passive: admins edit the levels, and the game server saves the loadout and reports XP gains over RabbitMQ. Flyway-managed schema, 128 tests. |
| `service-commerce` | Working | Create, read, list, update and cancel purchases, with a purchase status state machine. A new purchase waits in `PENDING` until inventory grants its items or rejects it, and a rejected purchase keeps the reason. Mutations are admin-only, reads are open to game masters too. Flyway-managed schema, 85 tests. |
| `service-inventory` | Working | The item catalog, edited in the portal: templates with icons, item sets, and dealers with their stands. Templates and dealers can also be retired. Each character's coins, bag and equipment: equip, unequip, move, sort, and buy and sell at a dealer. Grants each purchase's items and answers commerce through RabbitMQ, and announces every equipment change for the game server. Flyway-managed schema, 197 tests. |
| `service-audit` | Partial | Keeps every event from player, commerce and inventory in MongoDB, template changes included, as a user that can only insert. A redelivery writes nothing new, and a field off its event type's allow-list is not stored. A read-only user browses the events, for example in MongoDB Compass. No endpoint yet. 16 tests. |
| `platform-commons` | Working | What every service shares: `BaseEntity`, the outbox, the auditor and the role converter. 58 tests. |
| `frontend-portal` | Working | Keycloak login, dashboard and own profile. Role-gated player list with each player's inventory and character levels, purchases, the item catalog with its sets, and dealers with their stands. |
| `infrastructure` | Working | nginx, Keycloak, Postgres, Redis, MongoDB, RabbitMQ and Mailpit, started with one `docker compose up`. Each service signs in to RabbitMQ as its own user. |
| `service-dungeon` | Planned | See the [development pathway](docs/design/pathway.md). |
| Game server | Partial | A Unity dedicated server with FishNet. Players meet in town copies of 20 and see each other move. It doesn't read `inventory.changed` or send progress reports over RabbitMQ yet. See [game server](docs/design/game-server.md). |
| Unity game client | Partial | Logs in through Keycloak, enters the town, and shows the inventory screen and the dealers' stands. It lives in its own repository. |

Some of the stack is wired but not yet earning its place. Redis runs in the
Compose stack for services that will need it, and no service connects to it
today.

A player has one character, made by their first `POST /players/me` — there is no
endpoint yet to create or delete one.

## Local Development Guide

### 1. Start Local Infrastructure

Before running any application code, start the necessary infrastructure dependencies (PostgreSQL, RabbitMQ, MongoDB, Keycloak) via Docker Compose.

```bash
cd infrastructure
cp .env.example .env   # first time only
docker compose up -d
```

After a pull, copy any new keys from `.env.example` into `.env`. Compose names a missing one and refuses to start. See [infrastructure/README.md](infrastructure/README.md) for what each container needs.

*(Ensure all containers are running and healthy before proceeding).*

### 2. Run Backend Services

Navigate to the module directory for any of the Spring Boot microservices to start them. The services use Maven and are configured to connect to the local Docker infrastructure by default.

To start all four at once, run `./scripts/run-all-local.sh` from the repository root. Name some of them, such as `./scripts/run-all-local.sh player inventory`, to start only those. Ctrl+C stops them all.

**Service Commerce:**

```bash
cd service-commerce
./run-local.sh
```

**Service Player:**

```bash
cd service-player
./run-local.sh
```

**Service Inventory:**

```bash
cd service-inventory
./run-local.sh
```

**Service Audit:**

```bash
cd service-audit
./run-local.sh
```

### 3. Start Frontend Portal

To run the Angular frontend portal:

```bash
cd frontend-portal
npm install
npm start
```

The frontend application will start up and be accessible locally at `http://localhost:4200`.

## Documentation

- [`docs/adr/`](docs/adr/README.md) — Architecture Decision Records: why the
  platform is built the way it is, one decision per file, in the order they were
  made.
- [`docs/design/`](docs/design/) — game and technical design documents, and the
  development pathway.

## Contributor Guidelines

- Run linting and automated tests locally before opening a Pull Request.
- Follow the [Angular Style Guide](https://angular.io/guide/styleguide) for `frontend-portal`.
- Strict typing and explicit formatting are mandatory across all tiers of the stack.
