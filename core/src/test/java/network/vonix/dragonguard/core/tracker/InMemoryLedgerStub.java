package network.vonix.dragonguard.core.tracker;

import network.vonix.dragonguard.core.api.DragonAdapter;
import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.api.LedgerStore;
import network.vonix.dragonguard.core.events.DragonEvent;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/** Minimal in-memory LedgerStore stub for tracker tests. Subagent B owns the real one. */
class InMemoryLedgerStub implements LedgerStore {

    final Map<UUID, DragonSnapshot> rows  = new LinkedHashMap<>();
    final Map<UUID, Status>         status = new HashMap<>();
    final List<DragonEvent>         events = new ArrayList<>();

    @Override
    public void upsert(DragonSnapshot snapshot) {
        rows.put(snapshot.entityUuid(), snapshot);
        status.putIfAbsent(snapshot.entityUuid(), Status.LIVE);
    }

    @Override
    public Optional<DragonSnapshot> latest(UUID entityUuid) {
        return Optional.ofNullable(rows.get(entityUuid));
    }

    @Override
    public List<DragonSnapshot> byOwner(UUID ownerUuid) {
        return rows.values().stream()
                .filter(s -> s.ownerUuid().map(o -> o.equals(ownerUuid)).orElse(false))
                .collect(Collectors.toList());
    }

    @Override
    public List<DragonSnapshot> lost() {
        return rows.entrySet().stream()
                .filter(e -> status.get(e.getKey()) == Status.LOST)
                .map(Map.Entry::getValue)
                .collect(Collectors.toList());
    }

    @Override
    public void setStatus(UUID entityUuid, Status s) { status.put(entityUuid, s); }

    @Override
    public void forget(UUID entityUuid) {
        rows.remove(entityUuid);
        status.remove(entityUuid);
    }

    @Override
    public void appendEvent(DragonEvent event) { events.add(event); }

    @Override
    public List<DragonEvent> recentEvents(UUID entityUuid, int limit) {
        List<DragonEvent> filtered = events.stream()
                .filter(e -> e.entityUuid().equals(entityUuid))
                .collect(Collectors.toList());
        Collections.reverse(filtered);
        return filtered.subList(0, Math.min(limit, filtered.size()));
    }

    @Override
    public void exportJson(Path path) throws IOException { /* unused */ }

    @Override
    public void importJson(Path path, boolean replace) throws IOException { /* unused */ }

    @Override
    public Stats stats() {
        long tracked = rows.size();
        long lostCount = status.values().stream().filter(s -> s == Status.LOST).count();
        Map<String, Long> bySpecies = rows.values().stream()
                .collect(Collectors.groupingBy(DragonSnapshot::entityTypeKey, Collectors.counting()));
        return new Stats(tracked, lostCount, 0L, 0L, bySpecies);
    }

    @Override
    public void close() { /* nothing */ }

    // ---------------- test conveniences ----------------

    Status statusOf(UUID id) { return status.get(id); }

    long countEventKind(Class<? extends DragonEvent> kind) {
        return events.stream().filter(kind::isInstance).count();
    }
}
