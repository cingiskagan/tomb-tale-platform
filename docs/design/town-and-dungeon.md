# Town and dungeon

The two places of Milestone 1, and what a player does there.

## The town

- A town copy holds 20 players. When every copy is full, a new one opens.
- A player who logs in appears at the spawn point as their character, with its name over its head. Players move with the touch joystick on Android and the keyboard on Steam, and see everyone in their copy move.
- Enemies stand on the town map, before the dungeons exist, and players fight them together. Which creature stands where is in `../tomb-tale-blender/docs/creatures.md`. **Not built yet:** today only the arena has enemies, four skeletons.
- A player who dies in the town comes back at the fire after 5 seconds.
- A player who leaves the game leaves the town.

## One place per player

A player is in one place at a time. A second login, on any device, replaces the first connection and puts the player where the first one was: in the same dungeon copy if it still runs, otherwise in a town.

## A run

**Not built yet.**

- A party of 1 to 5 players leaves the town for a dungeon copy of its own.
- **Win:** every enemy is dead. **Loss:** every player is dead. Either way, the party returns to the town.
- Players appear at the layout's player spawn points.
- Enemies appear at the layout's enemy spawn points, all at once when the run starts. There is no wave manager yet.
- The copy closes when its last player leaves. So a solo player whose phone crashes comes back in a town.
- There is no matchmaker yet: the game server moves the party into a new copy inside its own process. It also makes the run's `runId`, until an [allocator](game-server.md#scaling) does.
- At the end, the server reports the run with its `runId`, so a repeat counts once, and service-player keeps the count of runs played. The report is an event, sent [like any other](events.md#from-the-game-server). Its fields are not decided.

## Layouts

**Not built yet.**

- The first dungeon has one fixed layout, written in the format that `service-dungeon` will produce. Later, every run gets a layout from that service, and the game server doesn't change.
- `service-dungeon` keeps its floors in PostgreSQL, as `jsonb`. It builds rooms and corridors from templates and a seed, several floors at once (`CompletableFuture`, `ForkJoinPool`), and keeps batches of seeds ready. An Angular viewer shows the results.
- The game server sends the party the layout, never the seed, because Java and C# use different random generators: one seed would build two different dungeons.

## The dungeon lock

A player in a dungeon holds a lock on their character's inventory. It blocks what crosses the dungeon's border: the dealers, [the marketplace](economy.md#the-marketplace), and any later stash or transfer. Equips and bag moves stay open, because the items stay with the character.

**Not built yet:** nothing sets, renews, clears or shows the lock. Only its two columns and the dealers' check exist.

- The lock is a lease on the character's row: the run's id, and the time it lasts until, by inventory's clock. Other services read it through inventory's API.
- The game server sets it when a run starts, renews it for the party every 30 seconds and clears it when the run ends. If the server crashes, the lock ends by itself within about two minutes.
- A renewal or a clear names its run, and inventory ignores one for another run. So one game server can't end a lock that another holds.
- Every check runs under the [character lock](items.md#the-character-lock), so a run can't start between the check and the action.
- Inside a dungeon, party members may trade items with each other, because the party is cut off from the world outside. Both characters must hold the lock for the same run, so a server can't trade between two dungeons.
- `platform_admin` changes nothing while the lock is on.

## Open

- How a party forms.
- Whether a dungeon waits for a player to reconnect.
- What happens to a player at 0 HP during a run, for example gone until the run ends.
