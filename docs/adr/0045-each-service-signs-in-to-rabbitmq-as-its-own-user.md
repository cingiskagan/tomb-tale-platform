# 45. Each service signs in to RabbitMQ as its own user

- **Date:** 2026-12-18
- **Status:** accepted

## Context

All four services signed in as the broker's administrator, and the broker listened on every interface. Whoever
held that one password could publish a forged `purchase.created` and mint items, or delete another service's
exchange. Each service also declared its queues as it started, so a new broker dropped a service's copy of any
event published before that service first ran.

## Decision

We will give each service a user, made by `infrastructure/rabbitmq/add-users.sh`, that publishes only to its own
exchange, reads only its own queues, and declares nothing. `definitions.json` declares every exchange, queue and
binding, and the broker loads it before any service starts. Each queue dead-letters to its `.dlq` through a
policy, which can change on a live queue and, unlike a queue argument, needs no write access to the default
exchange, access that would publish to every queue. Only the game server declares queues, one per instance that
lives as long as its connection. The broker listens on localhost only.

## Consequences

- One service's password sends only that service's events. Each exchange's test shows every other user refused.
- A new queue goes in the file with its binding, `.dlq` and policy. A service whose queue is missing stops at
  startup, so its consumer test, which loads the file, catches the gap.
- A queue fills from the broker's first start, also while its service is down, so its depth needs an alert.
- RabbitMQ applies one policy per queue, so add a setting to the queue's existing policy: a second one would replace
  it and stop dead-lettering. An import never deletes a queue or changes its arguments, which win over a policy.
- `.env` holds five broker passwords instead of one.
