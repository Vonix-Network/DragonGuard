package network.vonix.dragonguard.core.commands;

import network.vonix.dragonguard.core.api.DragonAdapter;
import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.api.LedgerStore;
import network.vonix.dragonguard.core.api.PermsBackend;
import network.vonix.dragonguard.core.events.DragonEvent;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

/**
 * Shared fake services for handler unit tests.
 * Lives in src/test/java alongside the test classes that use it.
 */
public final class FakeServices {

    public final FakeLedger ledger = new FakeLedger();
    public final FakeAdapter adapter = new FakeAdapter();
    public final FakePerms perms = new FakePerms();
    public final FakeRestore restore = new FakeRestore();

    public CommandHandler.CommandServices svc() {
        return new CommandHandler.CommandServices(ledger, adapter, perms, restore);
    }

    public static DragonSnapshot snapshot(UUID id, UUID owner, String name) {
        return new DragonSnapshot(
            id, "isleofberk:night_fury", name,
            Optional.ofNullable(owner),
            Optional.ofNullable(owner == null ? null : "Owner-" + owner.toString().substring(0, 4)),
            "minecraft:overworld",
            100.0, 64.0, 200.0,
            6L, 12L,
            20.0f, 20.0f,
            new byte[]{1, 2, 3},
            System.currentTimeMillis()
        );
    }

    // ── fakes ────────────────────────────────────────────────────────────

    public static final class FakeLedger implements LedgerStore {
        public final Map<UUID, DragonSnapshot> rows = new HashMap<>();
        public final Map<UUID, Status> status = new HashMap<>();
        public final List<DragonEvent> events = new ArrayList<>();
        public final Set<UUID> forgotten = new HashSet<>();
        public boolean exported = false;
        public boolean importedReplace = false;

        @Override public void upsert(DragonSnapshot s) { rows.put(s.entityUuid(), s); }
        @Override public Optional<DragonSnapshot> latest(UUID e) { return Optional.ofNullable(rows.get(e)); }
        @Override public List<DragonSnapshot> byOwner(UUID o) {
            List<DragonSnapshot> out = new ArrayList<>();
            for (DragonSnapshot s : rows.values()) if (s.ownerUuid().map(o::equals).orElse(false)) out.add(s);
            return out;
        }
        @Override public List<DragonSnapshot> lost() { return new ArrayList<>(rows.values()); }
        @Override public void setStatus(UUID e, Status s) { status.put(e, s); }
        @Override public void forget(UUID e) { forgotten.add(e); rows.remove(e); }
        @Override public void appendEvent(DragonEvent ev) { events.add(ev); }
        @Override public List<DragonEvent> recentEvents(UUID e, int limit) {
            List<DragonEvent> out = new ArrayList<>();
            for (DragonEvent ev : events) if (ev.entityUuid().equals(e)) out.add(ev);
            return out;
        }
        @Override public void exportJson(Path p) throws IOException { exported = true; }
        @Override public void importJson(Path p, boolean r) throws IOException { importedReplace = r; }
        @Override public Stats stats() {
            return new Stats(rows.size(), 0, 0, 0,
                Map.of("isleofberk:night_fury", (long) rows.size()));
        }
        @Override public void close() {}
    }

    public static final class FakeAdapter implements DragonAdapter {
        public boolean teleportOk = true;
        public boolean persistenceOk = true;

        @Override public List<DragonSnapshot> listLoadedDragons() { return List.of(); }
        @Override public Optional<DragonSnapshot> findLoaded(UUID e) { return Optional.empty(); }
        @Override public Optional<DragonSnapshot> snapshotNow(UUID e) {
            return Optional.of(snapshot(e, null, "Live-" + e.toString().substring(0, 4)));
        }
        @Override public Optional<UUID> restoreFromSnapshot(DragonSnapshot s, String d, double x, double y, double z) {
            return Optional.of(UUID.randomUUID());
        }
        @Override public boolean setPersistenceRequired(UUID e, boolean r) { return persistenceOk; }
        @Override public String resolvePlayerName(UUID p) { return "Player-" + p.toString().substring(0, 4); }
        @Override public boolean teleportTo(UUID e, UUID t) { return teleportOk; }
        @Override public boolean teleportToCoords(UUID e, String d, double x, double y, double z) { return teleportOk; }
        @Override public boolean isDragonEntityType(String k) { return true; }
        @Override public Path worldDir() { return Paths.get("/tmp/world"); }
    }

    public static final class FakePerms implements PermsBackend {
        public final Set<String> grantedNodes = new HashSet<>();
        public boolean allowAll = false;

        @Override public boolean hasPermission(UUID p, String n) { return allowAll || grantedNodes.contains(n); }
        @Override public int opLevel(UUID p) { return 0; }
        @Override public boolean isLuckPermsActive() { return false; }
    }

    public static final class FakeRestore implements RestoreFacade {
        public RestoreFacade.Result nextResult = RestoreFacade.Result.ok(UUID.randomUUID(), "ok");
        public RestoreFacade.BatchResult nextBatch = new RestoreFacade.BatchResult(1, 0, "done");

        @Override public Result restoreAtCaller(UUID d, UUID c) { return nextResult; }
        @Override public Result restoreToOwner(UUID d, UUID a) { return nextResult; }
        @Override public Result restoreAt(UUID d, UUID a, String dim, double x, double y, double z) { return nextResult; }
        @Override public BatchResult restoreAllForPlayer(UUID p, UUID a) { return nextBatch; }
    }
}
