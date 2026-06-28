package network.vonix.dragonguard.core.storage;

import network.vonix.dragonguard.core.api.DragonAdapter;
import network.vonix.dragonguard.core.api.LedgerStore;
import network.vonix.dragonguard.core.events.DragonEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SqliteLedgerStoreTest {

    @Test
    void upsertAndLatestHappyPath(@TempDir Path tmp) {
        Path db = tmp.resolve("ledger.db");
        try (SqliteLedgerStore store = new SqliteLedgerStore(db)) {
            UUID entity = UUID.randomUUID();
            UUID owner = UUID.randomUUID();
            DragonAdapter.DragonSnapshot s = TestSnapshots.live(entity, owner, "isleofberk:night_fury", 10, 64, -32);
            store.upsert(s);

            Optional<DragonAdapter.DragonSnapshot> got = store.latest(entity);
            assertTrue(got.isPresent());
            assertEquals("isleofberk:night_fury", got.get().entityTypeKey());
            assertEquals(owner, got.get().ownerUuid().orElseThrow());
            assertArrayEquals(new byte[]{1, 2, 3, 4, 5}, got.get().nbtBlob());

            // second upsert overwrites blob + position
            DragonAdapter.DragonSnapshot s2 = new DragonAdapter.DragonSnapshot(
                    entity, s.entityTypeKey(), s.displayName(), s.ownerUuid(), s.ownerName(),
                    s.dimensionKey(), 99, 99, 99, 6, 6, 18f, 20f,
                    new byte[]{9, 9}, System.currentTimeMillis());
            store.upsert(s2);
            assertEquals(99.0, store.latest(entity).orElseThrow().posX());
            assertArrayEquals(new byte[]{9, 9}, store.latest(entity).orElseThrow().nbtBlob());
        }
    }

    @Test
    void byOwnerFilters(@TempDir Path tmp) {
        try (SqliteLedgerStore store = new SqliteLedgerStore(tmp.resolve("a.db"))) {
            UUID owner = UUID.randomUUID();
            UUID other = UUID.randomUUID();
            store.upsert(TestSnapshots.live(UUID.randomUUID(), owner, "sp:a", 1, 2, 3));
            store.upsert(TestSnapshots.live(UUID.randomUUID(), owner, "sp:b", 4, 5, 6));
            store.upsert(TestSnapshots.live(UUID.randomUUID(), other, "sp:c", 7, 8, 9));

            List<DragonAdapter.DragonSnapshot> mine = store.byOwner(owner);
            assertEquals(2, mine.size());
            List<DragonAdapter.DragonSnapshot> theirs = store.byOwner(other);
            assertEquals(1, theirs.size());
        }
    }

    @Test
    void statusTransitionsAndLostQuery(@TempDir Path tmp) {
        try (SqliteLedgerStore store = new SqliteLedgerStore(tmp.resolve("a.db"))) {
            UUID e1 = UUID.randomUUID();
            UUID e2 = UUID.randomUUID();
            UUID owner = UUID.randomUUID();
            store.upsert(TestSnapshots.live(e1, owner, "sp:a", 0, 0, 0));
            store.upsert(TestSnapshots.live(e2, owner, "sp:a", 0, 0, 0));

            assertTrue(store.lost().isEmpty());

            store.setStatus(e1, LedgerStore.Status.LOST);
            store.setStatus(e2, LedgerStore.Status.DEAD);
            List<DragonAdapter.DragonSnapshot> lost = store.lost();
            assertEquals(1, lost.size());
            assertEquals(e1, lost.get(0).entityUuid());

            store.setStatus(e1, LedgerStore.Status.RESTORED);
            assertTrue(store.lost().isEmpty());

            store.forget(e2);
            assertTrue(store.latest(e2).isEmpty());
        }
    }

    @Test
    void appendAndRecentEvents(@TempDir Path tmp) {
        try (SqliteLedgerStore store = new SqliteLedgerStore(tmp.resolve("a.db"))) {
            UUID entity = UUID.randomUUID();
            UUID owner = UUID.randomUUID();
            long t0 = System.currentTimeMillis();
            store.appendEvent(new DragonEvent.Tamed(entity, t0, owner, "sp:nf"));
            store.appendEvent(new DragonEvent.Joined(entity, t0 + 1, "minecraft:overworld", 1, 2, 3));
            store.appendEvent(new DragonEvent.Despawned(entity, t0 + 2, "chunk-unload",
                    "minecraft:overworld", 1, 2, 3));
            store.appendEvent(new DragonEvent.Renamed(entity, t0 + 3, "Toothless", "NightFury"));

            List<DragonEvent> recent = store.recentEvents(entity, 10);
            assertEquals(4, recent.size());
            // newest first
            assertTrue(recent.get(0) instanceof DragonEvent.Renamed);
            assertTrue(recent.get(3) instanceof DragonEvent.Tamed);
            DragonEvent.Tamed tamed = (DragonEvent.Tamed) recent.get(3);
            assertEquals(owner, tamed.ownerUuid());
            assertEquals("sp:nf", tamed.species());

            List<DragonEvent> top2 = store.recentEvents(entity, 2);
            assertEquals(2, top2.size());
        }
    }

    @Test
    void exportJsonRoundtrip(@TempDir Path tmp) throws IOException {
        Path db1 = tmp.resolve("src.db");
        Path db2 = tmp.resolve("dst.db");
        Path json = tmp.resolve("export.json");

        UUID owner = UUID.randomUUID();
        UUID entity = UUID.randomUUID();
        try (SqliteLedgerStore src = new SqliteLedgerStore(db1)) {
            src.upsert(TestSnapshots.live(entity, owner, "sp:nf", 12, 65, 34));
            src.appendEvent(new DragonEvent.Tamed(entity, 1234L, owner, "sp:nf"));
            src.appendEvent(new DragonEvent.PersistenceForced(entity, 1235L, true));
            src.exportJson(json);
        }
        assertTrue(Files.size(json) > 0);

        try (SqliteLedgerStore dst = new SqliteLedgerStore(db2)) {
            dst.importJson(json, true);
            Optional<DragonAdapter.DragonSnapshot> got = dst.latest(entity);
            assertTrue(got.isPresent());
            assertEquals(owner, got.get().ownerUuid().orElseThrow());
            assertArrayEquals(new byte[]{1, 2, 3, 4, 5}, got.get().nbtBlob());
            assertEquals(12.0, got.get().posX());

            List<DragonEvent> evs = dst.recentEvents(entity, 10);
            assertEquals(2, evs.size());
            assertTrue(evs.get(1) instanceof DragonEvent.Tamed);
            assertTrue(evs.get(0) instanceof DragonEvent.PersistenceForced);
        }
    }

    @Test
    void statsReflectsLedgerState(@TempDir Path tmp) {
        try (SqliteLedgerStore store = new SqliteLedgerStore(tmp.resolve("s.db"))) {
            UUID owner = UUID.randomUUID();
            UUID e1 = UUID.randomUUID();
            UUID e2 = UUID.randomUUID();
            store.upsert(TestSnapshots.live(e1, owner, "sp:a", 0, 0, 0));
            store.upsert(TestSnapshots.live(e2, null, "sp:b", 0, 0, 0));
            store.setStatus(e1, LedgerStore.Status.LOST);

            LedgerStore.Stats s = store.stats();
            assertEquals(2L, s.tracked());
            assertEquals(1L, s.lost());
            assertEquals(1L, s.orphan());
            assertTrue(s.bySpecies().containsKey("sp:a"));
            assertTrue(s.bySpecies().containsKey("sp:b"));
        }
    }

    @Test
    void corruptDbThrows(@TempDir Path tmp) throws IOException {
        Path db = tmp.resolve("bad.db");
        // Write garbage bytes pretending to be a SQLite file.
        Files.write(db, new byte[]{'S','Q','L','i','t','e',' ','x',0,1,2,3,4,5,6,7,8,9,10,11,12,13,14,15});
        assertThrows(CorruptLedgerException.class, () -> {
            try (SqliteLedgerStore ignored = new SqliteLedgerStore(db)) {
                // ignored
            }
        });
    }

    @Test
    void importRejectsMalformedJson(@TempDir Path tmp) throws IOException {
        Path json = tmp.resolve("bad.json");
        Files.writeString(json, "{\"version\":999}");
        try (SqliteLedgerStore store = new SqliteLedgerStore(tmp.resolve("ok.db"))) {
            assertThrows(IOException.class, () -> store.importJson(json, true));
        }
    }
}
