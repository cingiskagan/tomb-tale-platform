# 45. Each service signs in to RabbitMQ as its own user

- **Date:** 2026-12-17
- **Status:** accepted

## Context

All four services signed in as the broker's administrator, and the broker listened on every interface. Whoever
held that one password, a compromised service included, could publish a forged `purchase.created` and mint
items, or delete another service's exchange. Each service also declared the exchanges it bound to, so it needed
the right to reconfigure them.

## Decision

We will give each service a user, made by `infrastructure/rabbitmq/add-users.sh`, that publishes only to its
own exchange, binds only its own queues to the exchanges it reads, and declares only what is named after it.
`definitions.json` declares the event exchanges, and no service may. Each service declares its own
`<service>.dead-letters` and dead-letters through it, not the default exchange: a queue that names that one needs
write access to it, and that access publishes to every queue. The broker listens on localhost only.

## Consequences

- One service's password sends only that service's events. Each exchange's test shows every other user refused.
- A new queue's name starts with its service's name, or the broker refuses it at startup. service-player's rights
  leave out `player.events` and its unrouted queue by name, because they share the prefix.
- A service's queues bind to event exchanges that only `definitions.json` makes, so tests load that file.
- The new dead-letter exchange changed every queue's arguments. A broker made before it refuses the old queues
  until someone deletes them.
- `.env` holds five broker passwords instead of one.
