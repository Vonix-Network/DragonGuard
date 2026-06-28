# DragonGuard — Shared Contracts (frozen, quote verbatim)

All Wave 1 subagents MUST quote these contracts verbatim. The parent will update this file between waves if contracts evolve — subagents NEVER edit it.

Package root: `network.vonix.dragonguard.core`

## 0. Module ownership matrix

| Subagent | Package | Files this subagent OWNS | Files this subagent NEVER touches |
|---|---|---|---|
| A — api/events | `.api`, `.events` | api/*.java, events/*.java | EVERYTHING ELSE |
| B — storage | `.storage` | storage/*.java | api/, events/, all sibling pkgs |
| C — tracker | `.tracker` | tracker/*.java | api/, events/, sibling pkgs |
| D — restore | `.restore` | restore/*.java | api/, events/, sibling pkgs |
| E — attribution | `.attribution` | attribution/*.java | api/, events/, sibling pkgs |
| F — commands | `.commands` | commands/*.java | api/, events/, sibling pkgs |
| G — perms | `.perms` | perms/*.java | api/, events/, sibling pkgs |
| H — config | `.config` | config/*.java | api/, events/, sibling pkgs |

**Wave 1 forbidden edits**: no subagent creates or edits `DragonGuardCore.java`, `network.vonix.dragonguard.mc.*`, build.gradle, settings.gradle, libs.versions.toml. Parent owns wiring.

## 1. Core public API (subagent A owns this file)

```java
// api/DragonAdapter.java — loader provides this; core consumes it via reflection-FREE interface
package network.vonix.dragonguard.core.api;

import java.util.Optional;
import java.util.UUID;
import java.util.List;

/**
 * Adapter the Forge loader provides to the core engine.
 * Core code NEVER imports net.minecraft.* — only this interface.
 * Loader implementation lives in mc-1.18.2/forge/.../adapter/.
 */
public interface DragonAdapter {

    /** Snapshot of a live or stored dragon. Loader serializes/deserializes NBT to this shape. */
    record DragonSnapshot(
        UUID entityUuid,
        String entityTypeKey,          // e.g. "isleofberk:night_fury"
        String displayName,            // custom name or default
        Optional<UUID> ownerUuid,
        Optional<String> ownerName,
        String dimensionKey,           // e.g. "minecraft:overworld"
        double posX, double posY, double posZ,
        long chunkX, long chunkZ,
        float health, float maxHealth,
        byte[] nbtBlob,                // full SNBT-encoded entity NBT, opaque to core
        long snapshotEpochMs
    ) {}

    /** Return all currently-loaded dragons across all dimensions. */
    List<DragonSnapshot> listLoadedDragons();

    /** Look up a dragon by entity UUID across all loaded dimensions. Empty if not loaded. */
    Optional<DragonSnapshot> findLoaded(UUID entityUuid);

    /** Snapshot a single loaded dragon now. Empty if entity not loaded. */
    Optional<DragonSnapshot> snapshotNow(UUID entityUuid);

    /**
     * Restore a dragon at the given position from a stored snapshot.
     * Returns the new entity UUID on success (may differ from snapshot.entityUuid
     * if entity-uuid collision). Empty on failure.
     */
    Optional<UUID> restoreFromSnapshot(DragonSnapshot snapshot,
                                        String targetDimensionKey,
                                        double x, double y, double z);

    /**
     * Force PersistenceRequired=true on a loaded dragon (defeats vanilla & LetMeDespawn culling).
     * Returns true if entity was found and flag set.
     */
    boolean setPersistenceRequired(UUID entityUuid, boolean required);

    /** Look up offline player name. Returns "<unknown>" if unresolvable. */
    String resolvePlayerName(UUID playerUuid);

    /** Teleport entity to player. Returns true on success. */
    boolean teleportTo(UUID entityUuid, UUID targetPlayerUuid);

    /** Teleport entity to coords in a dimension. */
    boolean teleportToCoords(UUID entityUuid, String dimensionKey, double x, double y, double z);

    /** True if the entity type key looks like a dragon (e.g. matches a configured species pattern). */
    boolean isDragonEntityType(String entityTypeKey);

    /** Path to the server world directory (where DB + backups live). */
    java.nio.file.Path worldDir();
}
```

```java
// api/LedgerStore.java — subagent B implements; core consumers depend on this interface
package network.vonix.dragonguard.core.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LedgerStore extends AutoCloseable {

    /** Insert or update a dragon's tracking record. NBT blob replaced. */
    void upsert(DragonAdapter.DragonSnapshot snapshot);

    /** Get the most recent snapshot for an entity UUID. */
    Optional<DragonAdapter.DragonSnapshot> latest(UUID entityUuid);

    /** All dragons owned by a player (any status). */
    List<DragonAdapter.DragonSnapshot> byOwner(UUID ownerUuid);

    /** All dragons currently flagged "lost" (suspect despawn). */
    List<DragonAdapter.DragonSnapshot> lost();

    /** Mark dragon status. Statuses: LIVE, LOST, RESTORED, DEAD, FORGOTTEN. */
    void setStatus(UUID entityUuid, Status status);

    /** Drop from ledger (irreversible). */
    void forget(UUID entityUuid);

    /** Append an event row. */
    void appendEvent(network.vonix.dragonguard.core.events.DragonEvent event);

    /** Last N events for an entity, newest first. */
    List<network.vonix.dragonguard.core.events.DragonEvent> recentEvents(UUID entityUuid, int limit);

    /** Bulk export as JSON to the given path. */
    void exportJson(java.nio.file.Path path) throws java.io.IOException;

    /** Bulk import from JSON. Merge or replace. */
    void importJson(java.nio.file.Path path, boolean replace) throws java.io.IOException;

    /** Counts for /dragonadmin stats. */
    Stats stats();

    enum Status { LIVE, LOST, RESTORED, DEAD, FORGOTTEN }
    record Stats(long tracked, long lost, long restoredLifetime, long orphan,
                 java.util.Map<String,Long> bySpecies) {}

    @Override void close();
}
```

```java
// api/PermsBackend.java
package network.vonix.dragonguard.core.api;

import java.util.UUID;

public interface PermsBackend {
    /** Check if player has the permission node. Op-level fallback decides for non-LP. */
    boolean hasPermission(UUID playerUuid, String node);

    /** Resolve user's op level (vanilla 0-4). */
    int opLevel(UUID playerUuid);

    /** True if LuckPerms is available + connected. */
    boolean isLuckPermsActive();
}
```

## 2. Events (subagent A owns these)

```java
// events/DragonEvent.java — sealed record-of-records pattern
package network.vonix.dragonguard.core.events;

import java.util.UUID;

public sealed interface DragonEvent permits
    DragonEvent.Tamed, DragonEvent.Joined, DragonEvent.Despawned,
    DragonEvent.Died, DragonEvent.Restored, DragonEvent.Renamed,
    DragonEvent.OwnerChanged, DragonEvent.PersistenceForced,
    DragonEvent.AdminAction {

    UUID entityUuid();
    long epochMs();

    record Tamed(UUID entityUuid, long epochMs, UUID ownerUuid, String species)         implements DragonEvent {}
    record Joined(UUID entityUuid, long epochMs, String dimension, double x, double y, double z) implements DragonEvent {}
    record Despawned(UUID entityUuid, long epochMs, String reason, String lastDimension,
                     double lastX, double lastY, double lastZ)                          implements DragonEvent {}
    record Died(UUID entityUuid, long epochMs, String causeKey, UUID killerUuid)         implements DragonEvent {}
    record Restored(UUID entityUuid, long epochMs, UUID adminUuid, String dimension,
                    double x, double y, double z)                                       implements DragonEvent {}
    record Renamed(UUID entityUuid, long epochMs, String oldName, String newName)       implements DragonEvent {}
    record OwnerChanged(UUID entityUuid, long epochMs, UUID fromOwner, UUID toOwner)    implements DragonEvent {}
    record PersistenceForced(UUID entityUuid, long epochMs, boolean required)           implements DragonEvent {}
    record AdminAction(UUID entityUuid, long epochMs, UUID adminUuid, String action,
                       String detail)                                                   implements DragonEvent {}
}
```

## 3. SQLite schema (subagent B owns; quote verbatim in DDL)

```sql
-- DDL: subagent B creates EXACTLY these tables. Versioned via PRAGMA user_version=1.
CREATE TABLE IF NOT EXISTS dragons (
    entity_uuid       TEXT PRIMARY KEY,
    entity_type_key   TEXT NOT NULL,
    display_name      TEXT,
    owner_uuid        TEXT,
    owner_name        TEXT,
    dimension_key     TEXT NOT NULL,
    pos_x             REAL NOT NULL,
    pos_y             REAL NOT NULL,
    pos_z             REAL NOT NULL,
    chunk_x           INTEGER NOT NULL,
    chunk_z           INTEGER NOT NULL,
    health            REAL NOT NULL,
    max_health        REAL NOT NULL,
    nbt_blob          BLOB NOT NULL,
    snapshot_epoch_ms INTEGER NOT NULL,
    status            TEXT NOT NULL DEFAULT 'LIVE',  -- LIVE|LOST|RESTORED|DEAD|FORGOTTEN
    first_seen_epoch_ms INTEGER NOT NULL,
    updated_epoch_ms  INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_dragons_owner    ON dragons(owner_uuid);
CREATE INDEX IF NOT EXISTS idx_dragons_status   ON dragons(status);
CREATE INDEX IF NOT EXISTS idx_dragons_species  ON dragons(entity_type_key);

CREATE TABLE IF NOT EXISTS dragon_events (
    id                INTEGER PRIMARY KEY AUTOINCREMENT,
    entity_uuid       TEXT NOT NULL,
    epoch_ms          INTEGER NOT NULL,
    event_kind        TEXT NOT NULL,   -- TAMED|JOINED|DESPAWNED|DIED|RESTORED|RENAMED|OWNER_CHANGED|PERSISTENCE_FORCED|ADMIN_ACTION
    payload_json      TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_events_entity ON dragon_events(entity_uuid);
CREATE INDEX IF NOT EXISTS idx_events_kind   ON dragon_events(event_kind);

CREATE TABLE IF NOT EXISTS dragon_aliases (
    entity_uuid       TEXT NOT NULL,
    alias             TEXT NOT NULL,
    PRIMARY KEY (entity_uuid, alias)
);

CREATE TABLE IF NOT EXISTS pending_transfers (
    transfer_id       TEXT PRIMARY KEY,
    entity_uuid       TEXT NOT NULL,
    from_owner        TEXT NOT NULL,
    to_owner          TEXT NOT NULL,
    expires_epoch_ms  INTEGER NOT NULL
);
```

## 4. Permission nodes (subagent F + G must use these EXACT strings)

```
dragonguard.player.*
dragonguard.player.list
dragonguard.player.info
dragonguard.player.find
dragonguard.player.locate
dragonguard.player.recall
dragonguard.player.recall.crossdim
dragonguard.player.rename
dragonguard.player.protect
dragonguard.player.transfer
dragonguard.player.disown
dragonguard.player.sit
dragonguard.player.follow
dragonguard.player.log
dragonguard.admin.*
dragonguard.admin.list
dragonguard.admin.audit
dragonguard.admin.trace
dragonguard.admin.restore
dragonguard.admin.restore.elsewhere
dragonguard.admin.restoreall
dragonguard.admin.snapshot
dragonguard.admin.setimmortal
dragonguard.admin.setowner
dragonguard.admin.forget
dragonguard.admin.purge
dragonguard.admin.export
dragonguard.admin.import
dragonguard.admin.backup
dragonguard.admin.config
dragonguard.admin.stats
dragonguard.admin.watch
dragonguard.admin.debug
dragonguard.admin.reload
dragonguard.bypass.cooldown
dragonguard.bypass.distance
dragonguard.bypass.ownership
```

## 5. Command tree (subagent F defines; loader registers via Brigadier)

`CommandNode` is a recursive plain-Java record — loader translates to Brigadier in mc-1.18.2/forge/.

```java
// commands/CommandSpec.java
package network.vonix.dragonguard.core.commands;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public sealed interface CommandSpec {
    String name();
    String permission();          // see Permission nodes
    String description();

    /** Each leaf command produces a CommandResult when handlers are wired. */
    record Leaf(
        String name,
        String permission,
        String description,
        List<ArgSpec> args,
        Class<? extends CommandHandler> handlerClass
    ) implements CommandSpec {}

    record Branch(
        String name,
        String permission,
        String description,
        List<CommandSpec> children
    ) implements CommandSpec {}

    record ArgSpec(String name, ArgType type, boolean optional, String description) {}
    enum ArgType { PLAYER, UUID, STRING, INT, NAME_OR_UUID, COORDS_XYZ, DIMENSION, PAGE }
}
```

```java
// commands/CommandHandler.java
package network.vonix.dragonguard.core.commands;

import java.util.Map;
import java.util.UUID;

public interface CommandHandler {
    CommandResult execute(CommandContext ctx);

    record CommandContext(
        UUID sender,
        boolean isConsole,
        java.util.Map<String,Object> args,
        CommandServices services
    ) {}

    record CommandServices(
        network.vonix.dragonguard.core.api.LedgerStore ledger,
        network.vonix.dragonguard.core.api.DragonAdapter adapter,
        network.vonix.dragonguard.core.api.PermsBackend perms
    ) {}

    record CommandResult(boolean ok, java.util.List<String> messages) {
        public static CommandResult ok(String... msgs) { return new CommandResult(true, java.util.List.of(msgs)); }
        public static CommandResult fail(String msg)   { return new CommandResult(false, java.util.List.of(msg)); }
    }
}
```

Top-level commands: `/dragon` (player), `/dragonadmin` (alias `/dga`). Full tree per the player + admin tables published earlier in the NIGHTSHIFT plan.

## 6. Config schema (subagent H owns)

HOCON (typesafe-config). Sample:

```hocon
dragonguard {
  database {
    file = "dragonguard.db"
    backup-interval-hours = 24
    backup-retain-days = 14
    backup-dir = "dragonguard-backups"
  }
  persistence {
    auto-protect-tamed = true     # set PersistenceRequired=true on every newly-tamed dragon
    enforce-on-load = true        # re-apply on chunk load
    sweep-interval-seconds = 300  # tracker scan period
  }
  cooldowns {
    recall-seconds = 300
    recall-cross-dim = true
    transfer-ttl-seconds = 60
  }
  restore {
    max-snapshot-age-days = 7
    warn-stale = true
  }
  metrics { bstats-enabled = true }
  brand { tag = "[DragonGuard]" color = "gold" }
  permissions { force-luckperms = false  default-op-level = 2 }
  species-allowlist = []  # if non-empty, ONLY these entity-type keys count as dragons
}
```

## 7. Logging + brand

- SLF4J logger name: `network.vonix.dragonguard`
- In-game brand: `[DragonGuard]` gold-bold, configurable per cfg
- Audit log: `logs/dragonguard-audit.log` (rotating, daily, retained 30d)

## 8. Test contract for each subagent

Every subagent MUST ship JUnit 5 tests under `core/src/test/java/.../<pkg>/`. Hit:
- Happy path
- Edge: empty input
- Edge: corrupt/mismatched data (e.g. NBT blob malformed)
- One concurrency case where applicable

Stop work at `gradle :core:compileJava` and `gradle :core:test` green. Do NOT run full build; parent does that.

## 9. STOP signals — subagent contract

- DO NOT touch `network.vonix.dragonguard.mc.*` (loader package — Wave 3 owns it)
- DO NOT create or edit `core/src/main/java/network/vonix/dragonguard/core/DragonGuardCore.java` (parent owns)
- DO NOT edit `build.gradle`, `settings.gradle`, `gradle/libs.versions.toml` (parent owns)
- DO NOT edit `SHARED-CONTRACTS.md` or `NIGHTSHIFT.md` (parent owns)
- DO NOT run `gradle build` or `./gradlew build` — parent does final build. Run `gradle :core:compileJava` + `gradle :core:test` only.
- DO commit your own files at the end of your work with `git add <your-files-only>` and a single descriptive commit; do NOT `git add -A`.
