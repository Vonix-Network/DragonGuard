// api/LedgerStore.java — subagent B implements; core consumers depend on this interface
package network.vonix.dragonguard.core.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence-layer contract for dragon tracking records and append-only event log.
 *
 * <p>Implemented by the storage module (subagent B). All core consumers depend only on
 * this interface so the backing store (SQLite today) can be swapped without churn.
 */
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

    /** Lifecycle status of a tracked dragon. */
    enum Status { LIVE, LOST, RESTORED, DEAD, FORGOTTEN }

    /** Aggregate counters returned by {@link #stats()}. */
    record Stats(long tracked, long lost, long restoredLifetime, long orphan,
                 java.util.Map<String,Long> bySpecies) {}

    @Override void close();
}
