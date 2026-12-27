# Game server

The Unity server that runs every town and dungeon, with FishNet. Why FishNet: [ADR 0048](../adr/0048-fishnet-runs-every-town-and-dungeon-in-one-unity-server.md). What the players do there is in [town and dungeon](town-and-dungeon.md).

**Not built yet:** the server's own login, reading a character's equipment and levels, RabbitMQ, dungeon copies, DTLS and a second process.

## One process, many copies

- The server is a dedicated build of the game project, so it reuses the game's physics, NavMesh and room prefabs. It runs as a container beside the platform.
- It keeps no permanent data, so any process can take any player.
- A town is a scene. FishNet stacks a new copy of it when the others are full.
- A dungeon is an empty scene, stacked once per party, that the server fills from the [layout](town-and-dungeon.md#layouts). FishNet loads it only for the party, and a player sees only the objects in their own scenes.
- Walls and floors are not network objects. Each side builds them from the layout, and only players, enemies, doors and loot cross the network.

### Dungeons and the NavMesh

- Each dungeon sits at its own world position, for example 1 km apart. Unity keeps all loaded NavMeshes in one navigation world and searches them by position, so in overlapping dungeons an enemy could land on another one's mesh and follow its corridors. It also keeps the physics apart, so the stacked scenes need no local physics.
- Only the server needs a NavMesh. It bakes one per dungeon from colliders, because a server build drops the vertex data of meshes that are only drawn, so a bake from those finds nothing.
- The NavMeshSurface sits on the dungeon's root and collects only its children. By default it collects every loaded scene, and would lay a second mesh over the other dungeons and the towns.
- The bake runs on worker threads through `UpdateNavMesh`, and only collecting the children takes the main thread. `BuildNavMesh` blocks the main thread, and would freeze every copy in the process.
- Enemies spawn after the bake, because an agent needs a NavMesh to stand on. When the dungeon unloads, its surface removes its NavMesh.

## Connecting

- The client sends its Keycloak access token through FishNet's authenticator. The server checks the signature against Keycloak's published keys, the issuer, the expiry, that the token was issued to the game's client (`azp` is `tombtale-game`) and that it carries the `player` role. Then it reads `public_id`. Any other token, such as the portal's, closes the connection.
- With a [Keycloak client of its own](../../infrastructure/README.md#keycloak), the server reads the player's character from service-player and shows its name. A player has one character for now, so there is nothing to choose. **Not built yet:** today it reads the name with the player's own token.

## A character's equipment

**Not built yet.** The server reads the equipment from inventory over REST when the player joins, and again each time [`inventory.changed`](items.md#telling-the-game-server) arrives.

- Each instance declares a queue of its own, which goes when its connection drops, and events sent meanwhile are lost ([ADR 0039](../adr/0039-the-game-server-reads-inventory-changed-from-its-own-queue.md)). So on every connect, the first and each later one, it binds its queue and starts consuming first, and then reads the inventory of every player it has. A change made during those reads waits in the queue and causes one more read.
- It keeps one read in flight per character. An event that arrives during a read marks the character, and a new read starts when that one ends. So an older answer never lands last, and a repeated or late event does no harm.
- Until the event arrives, combat uses the stats the server read last. That is usually a few seconds, because the outbox sends only every `OUTBOX_PUBLISH_INTERVAL`. While RabbitMQ is down, it lasts until RabbitMQ is back.
- First, a short test must show that RabbitMQ's .NET client works in the IL2CPP server build. If it doesn't, the server asks inventory for its players' equipment every few seconds instead.

## Authority

- **The client moves its own character,** and the server refuses impossible moves, such as too much speed or a path through a wall. Movement on the server needs prediction, the hardest part of network code, and PvE gains little from it. If PvP comes, movement moves to the server with FishNet's prediction, which is free.
- **The server decides the rest:** skills, damage, AI and loot. A client only asks to cast a skill. The server checks stamina and cooldown, resolves the hit, and tells every client.
- **Only the game server grants from play** ([ADR 0030](../adr/0030-the-game-is-a-public-client-with-offline-sessions-and-touches-only-its-own-data.md)). Purchases, dealer buys and the marketplace are the only other ways an item arrives.
- The platform still validates everything the server sends, with typed DTOs and Jakarta validation, like any other request.

## Transport

- FishNet's Unity Transport adapter carries Android and Steam players over one UDP transport, so they can share a town. Steam's own networking is out, because Android players have no Steam.
- The client's token travels on this connection, so the adapter's DTLS encryption must be on. It is off by default and needs a certificate. The server may run without it on the local network, but not once it leaves the dev machine.
- Tugboat, FishNet's default transport, has no encryption.

## Scaling

1. **Now:** one process. Its one main thread means that a heavy dungeon slows down everyone in it, so we scale with more processes, not bigger ones.
2. **Hundreds of players:** more processes, each a channel with its own towns and dungeons, so a party stays inside one process. An allocator, the matchmaker, places each party on a process with room and gives the client its address. Redis holds the channel list and the load. Party and chat reach across processes over RabbitMQ.
3. **Beyond that:** dungeons in short-lived processes, started by Agones or Edgegap.

Unity's Multiplay hosting takes no new servers since 2026-04-01, and Hathora closed on 2026-05-05. So the server stays a plain container that any host can run.

### Before a second process

- **A player's place.** One process keeps [one place per player](town-and-dungeon.md#one-place-per-player) from its own connections. With several, a Redis key per `public_id` holds the place. The allocator writes it, and it expires if the server dies. The [dungeon lock](town-and-dungeon.md#the-dungeon-lock) is a separate lease in inventory, so the two must agree.
- **`inventory.changed` goes only to the server that holds the character.** Today every server gets every character's events and ignores the players it doesn't have, which is fine for one process and under 50 players. Later, inventory sends `inventory.changed.<serverId>`, and each server binds only its own id:
  - The "in town" lease below and the dungeon lock then both record the server's id, so inventory knows who holds a character. For a character with neither, no server gets the event.
  - The event type stays `inventory.changed` for audit. So the outbox in `platform-commons`, which routes by the event type today, needs a routing key apart from it. Every service uses that outbox.
  - The game server's right to read `item.events` narrows to `inventory.changed.*` and keeps [`drop.granted`](drops.md#the-messages). On its side, only the `inventory.changed` key it binds changes.

### Before a second character

**An "in town" lease for the character in play.** Nothing records which character a player is playing, so a player's token equips and trades for any character it owns. That is harmless while each player has one. Before a second one, the game server sets and renews a lease like the dungeon lock's, and inventory refuses a player's change to a character without one.

## Limits

- A crash ends every town and dungeon in the process. Loot already granted stays, and the players come back in a town.
- We pin FishNet's version, because its versions break the API.
- Server code stays out of the client through `#if UNITY_SERVER || UNITY_EDITOR`.

## Open

- How much memory the server needs with players connected. Measure it before the dungeon builds on it.
- How a new server version meets the older clients that the Play Store still has installed.

## Sources

- [FishNet: scene stacking](https://fish-networking.gitbook.io/docs/guides/features/scene-management/scene-stacking)
- [FishNet: Unity Transport adapter](https://fish-networking.gitbook.io/docs/fishnet-building-blocks/transports/fishyunitytransport)
- [Unity: Dedicated Server optimizations](https://docs.unity.com/en-us/engine/current/manual/platform-specific/dedicated-server/get-started/optimizations)
- [Unity: NavMesh with additive scenes](https://docs.unity3d.com/cn/2022.3/Manual/nav-AdditiveLoading.html)
- [Unity: NavMeshSurface API](https://docs.unity3d.com/Packages/com.unity.ai.navigation@2.0/api/Unity.AI.Navigation.NavMeshSurface.html)
- [Unity: Multiplay deprecation notice](https://status.unity.com/info_notices/362941)
