package network.vonix.dragonguard.core.restore;

import network.vonix.dragonguard.core.api.DragonAdapter;
import network.vonix.dragonguard.core.api.LedgerStore;
import network.vonix.dragonguard.core.events.DragonEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RestoreServiceTest {

    private static final long NOW = 1_700_000_000_000L;

    private FakeAdapter adapter;
    private InMemoryLedger ledger;
    private CooldownRegistry cooldowns;
    private StalenessPolicy staleness;
    private RestoreService service;
    private MutableClock clock;

    private final UUID player = UUID.randomUUID();
    private final UUID admin  = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        adapter   = new FakeAdapter();
        ledger    = new InMemoryLedger();
        clock     = new MutableClock(NOW);
        cooldowns = new CooldownRegistry(Duration.ofSeconds(30), clock);
        staleness = new StalenessPolicy(30 /* days */, true, clock);
        service   = new RestoreService(adapter, ledger, cooldowns, staleness, clock);
    }

    // ---------------------------------------------------------------------------- happy path

    @Test
    void restoreAtLastKnown_happyPath_setsStatusAppendsEventAndPinsPersistence() {
        UUID dragon = UUID.randomUUID();
        UUID newUuid = UUID.randomUUID();
        adapter.forcedNewUuid = newUuid;
        ledger.seed(snap(dragon, "minecraft:overworld", 10, 64, -8, NOW - 1000, Optional.of(player)));

        RestoreResult res = service.restoreAtLastKnown(dragon, player, false);

        assertTrue(res.ok(), () -> "expected success, got " + res);
        assertEquals(Optional.of(newUuid), res.newEntityUuid());
        assertNull(res.warning());
        assertEquals(LedgerStore.Status.RESTORED, ledger.statuses.get(newUuid));
        assertEquals(1, ledger.events.size());
        assertInstanceOf(DragonEvent.Restored.class, ledger.events.get(0));
        DragonEvent.Restored ev = (DragonEvent.Restored) ledger.events.get(0);
        assertEquals(newUuid, ev.entityUuid());
        assertEquals(player, ev.adminUuid());
        assertEquals("minecraft:overworld", ev.dimension());
        assertEquals(1, adapter.persistenceCalls.size());
        assertTrue(adapter.persistenceCalls.get(0).required());
    }

    // ------------------------------------------------------------------------ missing snapshot

    @Test
    void restoreAtLastKnown_missingSnapshot_failsNoSideEffects() {
        UUID dragon = UUID.randomUUID();
        RestoreResult res = service.restoreAtLastKnown(dragon, player, false);

        assertFalse(res.ok());
        assertEquals(RestoreResult.Reasons.NO_SNAPSHOT, res.reason());
        assertTrue(adapter.restoreCalls.isEmpty());
        assertTrue(ledger.events.isEmpty());
        // Cooldown must NOT arm on missing-snapshot (player would be punished for typo).
        assertTrue(cooldowns.isReady(player));
    }

    // -------------------------------------------------------------------- stale snapshot warn

    @Test
    void restoreAtLastKnown_staleSnapshot_succeedsWithWarning() {
        UUID dragon = UUID.randomUUID();
        long ancient = NOW - Duration.ofDays(45).toMillis();
        ledger.seed(snap(dragon, "minecraft:overworld", 0, 70, 0, ancient, Optional.of(player)));

        RestoreResult res = service.restoreAtLastKnown(dragon, player, false);

        assertTrue(res.ok());
        assertNotNull(res.warning());
        assertTrue(res.warning().contains(RestoreResult.Warnings.STALE_SNAPSHOT));
    }

    // ----------------------------------------------------------------------- cooldown blocks

    @Test
    void cooldown_blocksRepeatRestore_butAdminBypassWorks() {
        UUID dragon = UUID.randomUUID();
        ledger.seed(snap(dragon, "minecraft:overworld", 1, 64, 1, NOW, Optional.of(player)));

        RestoreResult first = service.restoreAtLastKnown(dragon, player, false);
        assertTrue(first.ok());

        // Immediate second attempt by same player: blocked.
        RestoreResult second = service.restoreAtLastKnown(dragon, player, false);
        assertFalse(second.ok());
        assertEquals(RestoreResult.Reasons.COOLDOWN, second.reason());

        // Admin bypass goes through.
        adapter.forcedNewUuid = null;
        RestoreResult adminAttempt = service.restoreAtLastKnown(dragon, admin, true);
        assertTrue(adminAttempt.ok());

        // After cooldown elapses, player can try again.
        clock.advance(Duration.ofSeconds(31));
        RestoreResult third = service.restoreAtLastKnown(dragon, player, false);
        assertTrue(third.ok());
    }

    // -------------------------------------------------------------- owner-fallback on bad coords

    @Test
    void restoreAtLastKnown_invalidCoords_fallsBackToOwner() {
        UUID dragon = UUID.randomUUID();
        UUID newUuid = UUID.randomUUID();
        adapter.forcedNewUuid = newUuid;
        // NaN y to trip invalid-coords detection.
        ledger.seed(snap(dragon, "minecraft:overworld", 0, Double.NaN, 0, NOW, Optional.of(player)));

        RestoreResult res = service.restoreAtLastKnown(dragon, player, false);

        assertTrue(res.ok());
        assertNotNull(res.warning());
        assertTrue(res.warning().contains(RestoreResult.Warnings.OWNER_FALLBACK));
        // Adapter spawn should have used safe coords, not NaN.
        assertEquals(1, adapter.restoreCalls.size());
        var call = adapter.restoreCalls.get(0);
        assertFalse(Double.isNaN(call.y()));
        // Teleport-to-owner must have been invoked.
        assertEquals(1, adapter.teleportCalls.size());
        assertEquals(player, adapter.teleportCalls.get(0).player());
    }

    @Test
    void restoreToOwner_noOwner_fails() {
        UUID dragon = UUID.randomUUID();
        ledger.seed(snap(dragon, "minecraft:overworld", 0, 64, 0, NOW, Optional.empty()));

        RestoreResult res = service.restoreToOwner(dragon, admin, true);
        assertFalse(res.ok());
        assertEquals(RestoreResult.Reasons.NO_OWNER, res.reason());
    }

    // -------------------------------------------------------------------- bulk partial failure

    @Test
    void restoreAll_aggregatesPartialFailures() {
        UUID owner = UUID.randomUUID();
        UUID d1 = UUID.randomUUID();
        UUID d2 = UUID.randomUUID();
        UUID d3 = UUID.randomUUID();
        ledger.seed(snap(d1, "minecraft:overworld", 1, 64, 1, NOW, Optional.of(owner)));
        ledger.seed(snap(d2, "minecraft:overworld", 2, 64, 2, NOW, Optional.of(owner)));
        ledger.seed(snap(d3, "minecraft:overworld", 3, 64, 3, NOW, Optional.of(owner)));

        // Make the adapter fail on the SECOND restore call only.
        adapter = new FakeAdapter() {
            int n = 0;
            @Override
            public Optional<UUID> restoreFromSnapshot(DragonSnapshot snapshot,
                                                     String targetDimensionKey,
                                                     double x, double y, double z) {
                n++;
                restoreCalls.add(new RestoreCall(snapshot.entityUuid(), targetDimensionKey, x, y, z));
                if (n == 2) return Optional.empty();
                return Optional.of(UUID.randomUUID());
            }
        };
        service = new RestoreService(adapter, ledger, cooldowns, staleness, clock);

        BulkRestoreReport report = service.restoreAll(owner, admin);

        assertEquals(owner, report.ownerUuid());
        assertEquals(3, report.attempted());
        assertEquals(2, report.succeeded());
        assertEquals(1, report.failed());
        assertEquals(3, report.results().size());
        assertTrue(report.results().get(0).result().ok());
        assertFalse(report.results().get(1).result().ok());
        assertEquals(RestoreResult.Reasons.ADAPTER_FAILED, report.results().get(1).result().reason());
        assertTrue(report.results().get(2).result().ok());

        // 2 successful restores -> 2 RESTORED events.
        long restoredEventCount = ledger.events.stream()
                .filter(e -> e instanceof DragonEvent.Restored).count();
        assertEquals(2, restoredEventCount);
    }

    // --------------------------------------------------------------- persistence flag warning

    @Test
    void persistenceFlagFailure_attachesWarningButStillSucceeds() {
        UUID dragon = UUID.randomUUID();
        ledger.seed(snap(dragon, "minecraft:overworld", 0, 64, 0, NOW, Optional.of(player)));
        adapter.persistenceFlagSucceeds = false;

        RestoreResult res = service.restoreAtLastKnown(dragon, player, false);
        assertTrue(res.ok());
        assertTrue(res.warning().contains(RestoreResult.Warnings.PERSISTENCE_FAILED));
    }

    @Test
    void persistenceFlagThrows_isSwallowedAndWarned() {
        UUID dragon = UUID.randomUUID();
        ledger.seed(snap(dragon, "minecraft:overworld", 0, 64, 0, NOW, Optional.of(player)));
        adapter.throwOnPersistence = true;

        RestoreResult res = service.restoreAtLastKnown(dragon, player, false);
        assertTrue(res.ok());
        assertTrue(res.warning().contains(RestoreResult.Warnings.PERSISTENCE_FAILED));
    }

    // ---------------------------------------------------------------------------- restoreAtCoords

    @Test
    void restoreAtCoords_passesExplicitCoords() {
        UUID dragon = UUID.randomUUID();
        ledger.seed(snap(dragon, "minecraft:overworld", 0, 64, 0, NOW, Optional.of(player)));

        RestoreResult res = service.restoreAtCoords(dragon, "minecraft:the_nether",
                100, 80, 200, admin, true);

        assertTrue(res.ok());
        var call = adapter.restoreCalls.get(0);
        assertEquals("minecraft:the_nether", call.dim());
        assertEquals(100, call.x());
        assertEquals(80, call.y());
        assertEquals(200, call.z());
    }

    // ------------------------------------------------------------------------------ helpers

    private static DragonAdapter.DragonSnapshot snap(UUID id,
                                                     String dim,
                                                     double x, double y, double z,
                                                     long epoch,
                                                     Optional<UUID> owner) {
        return new DragonAdapter.DragonSnapshot(
                id, "isleofberk:night_fury", "Toothless",
                owner, owner.map(o -> "owner-" + o),
                dim, x, y, z, (long)(x/16), (long)(z/16),
                20f, 20f, new byte[]{1,2,3}, epoch);
    }

    /** Manually advanceable clock so tests are deterministic. */
    static final class MutableClock extends Clock {
        private long millis;
        MutableClock(long startMs) { this.millis = startMs; }
        void advance(Duration d) { millis += d.toMillis(); }
        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(millis); }
        @Override public long millis() { return millis; }
    }
}
