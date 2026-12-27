# Tomb Tale Platform

> [!WARNING]
> This repository is open source only until the MVP stage. After that, new work is
> no longer published here. What is already published keeps its [MIT License](LICENSE).
> The Unity game client and server, and the art, are already closed source.

## Overview

Tomb Tale Platform is the monorepo for the "Tomb Tale Online RPG" services. This repository contains the platform microservices, the frontend web portal, and the shared infrastructure dependencies required to run the game ecosystem locally.

## Project Status

Nothing is deployed anywhere yet. Everything below runs locally against the
Docker Compose stack. What comes next is in the
[pathway](docs/design/pathway.md).

| Part | State | What it is for |
| --- | --- | --- |
| `service-player/` | Working | Player accounts, and their characters with a name, levels, XP and loadout. |
| `service-commerce/` | Working | Purchases. |
| `service-inventory/` | Working | The item catalog, the dealers, and each character's items and coins. |
| `service-audit/` | Partial | Keeps every domain event in MongoDB. No endpoint yet. |
| `platform-commons/` | Working | The Java code every service shares, such as the base entity and the outbox. |
| `frontend-portal/` | Working | The Angular web portal: login, profiles, and a debug panel for admins. |
| `infrastructure/` | Working | nginx, Keycloak, Postgres, Redis, MongoDB, RabbitMQ and Mailpit, started with one `docker compose up`. |
| `scripts/` | Working | Shared platform automation and CI/CD scripts. |
| `service-dungeon` | Planned | [Dungeon layouts](docs/design/town-and-dungeon.md#layouts). |
| Game server | Partial | The Unity [game server](docs/design/game-server.md). It lives in its own repository. |
| Unity game client | Partial | The game. It lives in the same repository as the game server. |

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
  platform is built the way it is, one decision per file.
- [`docs/design/`](docs/design/README.md) — how the game works, one file per
  game system, and where each kind of fact goes.

## Contributor Guidelines

- Run linting and automated tests locally before opening a Pull Request.
- Follow the [Angular Style Guide](https://angular.io/guide/styleguide) for `frontend-portal`.
- Strict typing and explicit formatting are mandatory across all tiers of the stack.
