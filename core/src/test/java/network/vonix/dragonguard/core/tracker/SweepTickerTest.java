package network.vonix.dragonguard.core.tracker;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.api.LedgerStore;
import network.vonix.dragonguard.core.events.DragonEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SweepTickerTest {

    private FakeDragonAdapter adapter;
    private InMemoryLedgerStub ledger;
    private SweepTicker ticker;

    @BeforeEach
    void setUp() {
        adapter = new FakeDragonAdapter("dragon:");
        ledger  = new InMemoryLedgerStub();
        ticker  = new SweepTicker(adapter, ledger, TrackingPolicy.defaults());
    }

    @AfterEach
    void tearDown() {
        ticker.stop();
    }

    // ---------------------------------------------------------------- helpers

    private static DragonSnapshot snap(UUID id, String type, double x, double y, double z, float hp) {
        return new DragonSnapshot(
                id, type, "Toothless",
                Optional.empty(), Optional.empty(),
                "minecraft:overworld",
                x, y, z,
                (long) (x / 16), (long) (z / 16),
                hp, 200.0f,
                new byte[]{1, 2, 3},
                1_000L
        );
    }

    // ---------------------------------------------------------------- tests

    @Test
    void sweep_addsNewlyLoadedAsLive() {
        UUID a = UUID.randomUUID();
        adapter.put(snap(a, "dragon:night_fury", 10, 64, 20, 100f));

        SweepResult r = ticker.runOnce();

        assertEquals(1, r.scanned());
        assertEquals(1, r.newlyTracked());
        assertEquals(0, r.refreshed());
        assertEquals(0, r.markedLost());
        assertEquals(0, r.skipped());
        assertEquals(0, r.errors());
        assertEquals(LedgerStore.Status.LIVE, ledger.statusOf(a));
        assertTrue(ledger.latest(a).isPresent());
    }

    @Test
    void sweep_skipsNonDragonEntityTypes() {
        UUID cow = UUID.randomUUID();
        adapter.put(snap(cow, "minecraft:cow", 0, 64, 0, 10f));

        SweepResult r = ticker.runOnce();

        assertEquals(1, r.scanned());
        assertEquals(0, r.newlyTracked());
        assertEquals(1, r.skipped());
        assertFalse(ledger.latest(cow).isPresent());
    }

    @Test
    void sweep_marksVanishedAsLost_andEmitsDespawnedWithLastCoords() {
        UUID a = UUID.randomUUID();
        adapter.put(snap(a, "dragon:night_fury", 11, 65, 22, 100f));
        ticker.runOnce(); // observed once -> tracked

        adapter.remove(a);
        SweepResult r = ticker.runOnce();

        assertEquals(0, r.scanned());
        assertEquals(1, r.markedLost());
        assertEquals(LedgerStore.Status.LOST, ledger.statusOf(a));
        assertEquals(1, ledger.countEventKind(DragonEvent.Despawned.class));

        DragonEvent.Despawned ev = (DragonEvent.Despawned) ledger.events.stream()
                .filter(DragonEvent.Despawned.class::isInstance).findFirst().orElseThrow();
        assertEquals(a, ev.entityUuid());
        assertEquals("minecraft:overworld", ev.lastDimension());
        assertEquals(11.0, ev.lastX(), 0.0001);
        assertEquals(65.0, ev.lastY(), 0.0001);
        assertEquals(22.0, ev.lastZ(), 0.0001);
    }

    @Test
    void sweep_refreshesExistingLiveDragons() {
        UUID a = UUID.randomUUID();
        adapter.put(snap(a, "dragon:night_fury", 0, 64, 0, 200f));
        ticker.runOnce();

        // Same entity, new position + health
        adapter.put(snap(a, "dragon:night_fury", 100, 70, 200, 150f));
        SweepResult r = ticker.runOnce();

        assertEquals(1, r.scanned());
        assertEquals(0, r.newlyTracked());
        assertEquals(1, r.refreshed());
        assertEquals(0, r.markedLost());

        DragonSnapshot latest = ledger.latest(a).orElseThrow();
        assertEquals(100.0, latest.posX(), 0.0001);
        assertEquals(150f, latest.health(), 0.0001);
    }

    @Test
    void sweep_oneBadDragonDoesNotBreakOthers() {
        UUID good = UUID.randomUUID();
        UUID poison = UUID.randomUUID();
        adapter.put(snap(good, "dragon:night_fury", 0, 64, 0, 100f));
        adapter.put(snap(poison, "dragon:gronckle", 1, 64, 1, 100f));

        // poison ledger to throw on upsert for the second dragon
        LedgerStore wrapped = new InMemoryLedgerStub() {
            @Override
            public void upsert(DragonSnapshot s) {
                if (s.entityUuid().equals(poison)) throw new RuntimeException("nope");
                super.upsert(s);
            }
        };
        SweepTicker t = new SweepTicker(adapter, wrapped, TrackingPolicy.defaults());

        SweepResult r = t.runOnce();
        assertEquals(2, r.scanned());
        assertEquals(1, r.newlyTracked());
        assertEquals(1, r.errors());
    }

    @Test
    void sweep_survivesAdapterListThrowing() {
        adapter.throwOnList = true;
        SweepResult r = ticker.runOnce();
        assertEquals(SweepResult.empty(), r);
    }

    @Test
    void onTamed_upsertsLiveAndEmitsTamedEvent() {
        UUID dragon = UUID.randomUUID();
        UUID owner  = UUID.randomUUID();
        adapter.put(snap(dragon, "dragon:night_fury", 0, 64, 0, 100f));

        ticker.onTamed(dragon, owner);

        assertEquals(LedgerStore.Status.LIVE, ledger.statusOf(dragon));
        assertEquals(1, ledger.countEventKind(DragonEvent.Tamed.class));
        DragonEvent.Tamed ev = (DragonEvent.Tamed) ledger.events.get(ledger.events.size() - 1);
        assertEquals(dragon, ev.entityUuid());
        assertEquals(owner, ev.ownerUuid());
        assertEquals("dragon:night_fury", ev.species());
    }

    @Test
    void onTamed_withoutAdapterSnapshotStillEmitsEvent() {
        UUID dragon = UUID.randomUUID();
        UUID owner  = UUID.randomUUID();
        // adapter has no entry for `dragon`
        ticker.onTamed(dragon, owner);
        assertEquals(1, ledger.countEventKind(DragonEvent.Tamed.class));
        assertFalse(ledger.latest(dragon).isPresent());
    }

    // ---------------------------------------------------------------- scheduler

    @Test
    void scheduledSweep_runsRepeatedlyAndStopShutsDown() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        FakeDragonAdapter counting = new FakeDragonAdapter("dragon:") {
            @Override
            public java.util.List<DragonSnapshot> listLoadedDragons() {
                calls.incrementAndGet();
                return super.listLoadedDragons();
            }
        };
        SweepTicker t = new SweepTicker(counting, new InMemoryLedgerStub(),
                new TrackingPolicy() {
                    @Override public Duration sweepInterval() { return Duration.ofMillis(40); }
                    @Override public Duration initialDelay()  { return Duration.ZERO; }
                });

        t.start();
        assertTrue(t.isRunning());

        // wait until at least 3 sweeps happen
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (calls.get() < 3 && System.nanoTime() < deadline) {
            Thread.sleep(20);
        }
        assertTrue(calls.get() >= 3, "expected scheduled ticks, got " + calls.get());

        t.stop();
        assertFalse(t.isRunning());

        int after = calls.get();
        Thread.sleep(150);
        assertEquals(after, calls.get(), "no more sweeps should run after stop()");
    }

    @Test
    void startIsIdempotent_andStopWithoutStartIsSafe() {
        SweepTicker t = new SweepTicker(adapter, ledger,
                TrackingPolicy.of(Duration.ofSeconds(60)));
        t.stop(); // before start: no-op
        t.start();
        t.start(); // idempotent
        assertTrue(t.isRunning());
        t.stop();
        assertFalse(t.isRunning());
    }

    @Test
    void runOnce_doesNotRequireStart() {
        UUID a = UUID.randomUUID();
        adapter.put(snap(a, "dragon:night_fury", 0, 64, 0, 100f));
        SweepResult r = ticker.runOnce();
        assertEquals(1, r.newlyTracked());
        assertFalse(ticker.isRunning());
    }
}
