# Data store research

The research behind [ADR 0026](../adr/0026-game-state-stays-in-postgres-and-mongodb-keeps-only-events.md), from October 2026. It is frozen: nobody updates it, and no task needs it. What holds today is in the [log policy](log-policy.md), and how items stack is in [items](items.md#templates-and-copies).

## What shipped games do

| System | Store | What it holds |
| --- | --- | --- |
| TrinityCore (World of Warcraft server) | MySQL | `item_instance` holds one row per stack with a `count` column. `character_inventory` maps that row to a bag and a slot. |
| rAthena (Ragnarok Online server) | MySQL | `inventory` holds `amount`, plus `card0` to `card3` and `option_id0` to `option_id4` as numbered columns. |
| EVE Online | Microsoft SQL Server | Items carry `quantity` and a `singleton` flag. The public engine reference is old, so the schema is the durable part. |
| Nakama (open-source game server) | PostgreSQL or CockroachDB | JSON documents in collections. Its inventory guidance keeps a stack count inside the JSON value. |
| PlayFab Economy v2 | not disclosed | One item id holds several stacks, each with an `amount` and a `StackId`. |
| Halo services | Azure Table Storage | All persistent player state, one partition per player. |
| Fortnite | DynamoDB and RDS | Accounts and in-game purchases. |
| Pokemon GO | Cloud Datastore, then Spanner | Game state moved to Spanner for ACID transactions. Bigtable holds the event log. |

Every published inventory schema above is relational. The document stores appear either as an API on top of a relational engine, as in Nakama, or as vendor advice with no named title behind it. TrinityCore shows the cost of the relational catalog: per-type variation becomes `stat_type1` to `stat_type10`, and the cap lives in C++ instead of the database. A `jsonb` column removes that cost without a second store.

## Where NoSQL earns its place

- Player-keyed state at extreme scale, as in Halo and Fortnite. The argument is single-key access under millions of concurrent players, not a flexible schema.
- Social graph and messaging. Riot moved chat from MySQL to Riak for friends lists, blocked lists and offline messages.
- Telemetry. Pokemon GO writes every action into Bigtable, and Fortnite pushes 125 million events per minute through Kinesis.
- Derived state. A leaderboard is a Redis sorted set, because `ZREVRANK` reads one player's rank from an order the store already keeps, in O(log N). MongoDB's `$rank` inside `$setWindowFields`, since 5.0, ranks a sorted partition on each call. That is the wrong cost for a rank that is read and updated constantly.

No scale argument above applies to this platform. Data shape is the argument that does.

## Candidate workloads

Each one waits for a named reader. Without a reader, the store is scaffolding.

1. **A record of deeds,** the audit trail. This is `service-audit` now. An append-only history of every event that affects a player or the system, read by an admin's timeline and in a fraud case. It is product data with its own retention, and regulated backends ask for the same: timestamped, immutable and replayable.
   - Record the actor and the subject apart. A game master who grants an item and a player who earns one are different facts.
   - Carry a correlation id across services, so a purchase and its item grant join into one story.
   - Store the outcome, and for a state change the value before and after.
   - Timestamp on the server. A client's timestamp is evidence of nothing.
   - Let the writer only insert, with no update and no delete.
   - Keep the history longer than the chargeback window, which runs past 120 days.
   - Write the document before acknowledging the message. No queue gets a message TTL, and somebody watches the dead-letter queue: a dropped message puts a hole in the record where a cheater sits.
2. **Gameplay statistics,** such as "which dungeon types do players repeat", "which builds level fastest" and "where do players stop playing". This is analytical work over one large event table. The games above answer it in a columnar store, BigQuery for Pokemon GO and Vertica at Riot, never in the operational database. ClickHouse is the self-hosted version. MongoDB's aggregation pipeline is enough while the event count stays small.
3. **Application logs.** Not this store. Structured JSON on stdout, plus ELK, OpenSearch or Loki when search is needed. Logs expire in weeks, and a record of deeds doesn't.

## Choosing between the stores

DB-Engines put MongoDB fifth overall and Redis seventh in February 2026, so both carry the same weight as experience. Redis is much lighter, and it is a different model: sorted sets and streams, not an archive. Elasticsearch answers search and recent aggregation, and it costs a JVM heap plus three to five times the disk of a columnar store. ClickHouse suits the gameplay statistics and stays one binary on one node, though its own benchmarks are vendor material and it sits outside the DB-Engines top ten.

## Sources

- [TrinityCore `item_instance`](https://trinitycore.atlassian.net/wiki/spaces/tc/pages/2130227/item_instance)
- [rAthena `main.sql`](https://github.com/rathena/rathena/blob/master/sql-files/main.sql)
- [EVE Static Data Export](https://wiki.eveuniversity.org/Static_Data_Export)
- [Nakama storage engine](https://heroiclabs.com/docs/nakama/concepts/storage/)
- [PlayFab Economy v2 inventory stacks](https://learn.microsoft.com/en-us/gaming/playfab/features/economy-v2/inventory/stacks)
- [Riot chat service persistence](https://www.riotgames.com/en/news/chat-service-architecture-persistence)
- [How Pokemon GO scales to millions of requests](https://cloud.google.com/blog/topics/developers-practitioners/how-pok%C3%A9mon-go-scales-millions-requests)
- [How Halo scaled with the saga pattern](https://blog.bytebytego.com/p/how-halo-on-xbox-scaled-to-10-million)
- [AWS and Fortnite case study](https://pages.awscloud.com/fortnite-case-study.html)
- [AWS for Games: choosing the right database](https://aws.amazon.com/blogs/gametech/player-profiles-to-leaderboards-choosing-the-right-aws-database-part-1/)
- [AWS: detecting fraud in games using machine learning](https://aws.amazon.com/blogs/gametech/fraud-detection-for-games-using-machine-learning/)
- [Best practices in casino game backend architecture](https://sdlccorp.com/post/best-practices-in-casino-game-backend-architecture/)
- [DB-Engines ranking](https://db-engines.com/en/ranking)
- [ClickHouse for gaming analytics and telemetry](https://clickhouse.com/industries/gaming)
