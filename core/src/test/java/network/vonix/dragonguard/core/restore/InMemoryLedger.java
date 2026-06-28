package network.vonix.dragonguard.core.restore;

import network.vonix.dragonguard.core.api.DragonAdapter;
import network.vonix.dragonguard.core.api.LedgerStore;
import network.vonix.dragonguard.core.events.DragonEvent;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Minimal in-memory ledger for restore tests. */
final class InMemoryLedger implements LedgerStore {

    final Map<UUID, DragonAdapter.DragonSnapshot> snapshots = new LinkedHashMap<>();
    final Map<UUID, Status> statuses = new HashMap<>();
    final List<DragonEvent> events = new ArrayList<>();

    void seed(DragonAdapter.DragonSnapshot s) {
        snapshots.put(s.entityUuid(), s);
        statuses.put(s.entityUuid(), Status.LIVE);
    }

    @Override public void upsert(DragonAdapter.DragonSnapshot snapshot) { seed(snapshot); }
    @Override public Optional<DragonAdapter.DragonSnapshot> latest(UUID entityUuid) {
        return Optional.ofNullable(snapshots.get(entityUuid));
    }
    @Override public List<DragonAdapter.DragonSnapshot> byOwner(UUID ownerUuid) {
        List<DragonAdapter.DragonSnapshot> out = new ArrayList<>();
        for (var s : snapshots.values()) {
            if (s.ownerUuid().isPresent() && s.ownerUuid().get().equals(ownerUuid)) out.add(s);
        }
        return out;
    }
    @Override public List<DragonAdapter.DragonSnapshot> lost() { return List.of(); }
    @Override public void setStatus(UUID entityUuid, Status status) { statuses.put(entityUuid, status); }
    @Override public void forget(UUID entityUuid) { snapshots.remove(entityUuid); statuses.remove(entityUuid); }
    @Override public void appendEvent(DragonEvent event) { events.add(event); }
    @Override public List<DragonEvent> recentEvents(UUID entityUuid, int limit) {
        List<DragonEvent> out = new ArrayList<>();
        for (int i = events.size() - 1; i >= 0 && out.size() < limit; i--) {
            if (events.get(i).entityUuid().equals(entityUuid)) out.add(events.get(i));
        }
        return out;
    }
    @Override public void exportJson(Path path) throws IOException {}
    @Override public void importJson(Path path, boolean replace) throws IOException {}
    @Override public Stats stats() { return new Stats(snapshots.size(), 0, 0, 0, Map.of()); }
    @Override public void close() {}
}
