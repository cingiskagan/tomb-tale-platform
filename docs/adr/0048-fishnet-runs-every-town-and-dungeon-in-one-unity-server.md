# 48. FishNet runs every town and dungeon in one Unity server

- **Date:** 2026-10-31
- **Status:** accepted

## Context

A town holds 20 players, and a dungeon one party of 5. The game isn't marketed, so fewer than 50 are online at first,
but the design must scale. The targets are the Play Store and Steam, with no browser build and no PvP. We want the least
work that keeps item, currency and progress grants on a server ([0030](0030-the-game-is-a-public-client-with-offline-sessions-and-touches-only-its-own-data.md)).

## Decision

We will use FishNet, the free version, in a Unity dedicated server build of the game project. One process holds every
town and every dungeon, in a container beside the platform.

## Consequences

- The server reuses the game's physics, NavMesh and room prefabs, so no simulation code is written twice.
- FishNet has one main developer and a [license](https://github.com/FirstGearGames/FishNet/blob/main/LICENSE.md) of its own, free for games. Its versions break the API.
- [Pro](https://fish-networking.gitbook.io/docs/overview/readme/pro-projects-and-support) costs $50 once, and nothing here needs it.
- Netcode for GameObjects is out: it syncs the server's scenes to every client, so each dungeon needs its own process.
- Mirror is the fallback: MIT, with free lag compensation. But party scenes are [example code](https://mirror-networking.gitbook.io/docs/manual/examples/multiple-additive-scenes) to adapt,
  and its prediction is experimental and covers only rigidbodies.
- Photon Fusion is out: it charges per online player, is closed source, and still needs our own servers for authority.
- Nakama, Colyseus or our own server is out: physics, NavMesh, room data and network code would all be built twice.

---

*Written after the fact, on 2026-12-27, from:* `8b07374` docs(design): the game server is a Unity build with FishNet
