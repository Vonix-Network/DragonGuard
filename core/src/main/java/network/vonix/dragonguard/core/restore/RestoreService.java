package network.vonix.dragonguard.core.restore;

import network.vonix.dragonguard.core.api.DragonAdapter;
import network.vonix.dragonguard.core.api.LedgerStore;
import network.vonix.dragonguard.core.events.DragonEvent;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * High-level restore orchestrator. Pulls a stored {@link DragonAdapter.DragonSnapshot} from the
 * {@link LedgerStore}, hands it to the {@link DragonAdapter} for rehydration, updates ledger
 * status to {@link LedgerStore.Status#RESTORED}, appends a {@link DragonEvent.Restored} event,
 * and attempts to pin the new entity with {@code PersistenceRequired=true}.
 *
 * <p>This class is the loader-agnostic core of the {@code /dragon recall} and
 * {@code /dragonadmin restore[*]} command families. Command-layer callers decide whether to
 * pass {@code adminBypass=true} (skips cooldown) based on the issuing player's permissions.
 *
 * <p>Thread-safety: stateless apart from the injected {@link CooldownRegistry}, which is itself
 * concurrent-safe. Multiple commands may invoke the service in parallel.
 */
public final class RestoreService {

    /** Sentinel "admin" UUID used to attribute events when restore is triggered by console / unattributable scheduling. */
    public static final UUID CONSOLE_ADMIN = new UUID(0L, 0L);

    private final DragonAdapter adapter;
    private final LedgerStore ledger;
    private final CooldownRegistry cooldowns;
    private final StalenessPolicy staleness;
    private final Clock clock;

    public RestoreService(DragonAdapter adapter,
                          LedgerStore ledger,
                          CooldownRegistry cooldowns,
                          StalenessPolicy staleness) {
        this(adapter, ledger, cooldowns, staleness, Clock.systemUTC());
    }

    public RestoreService(DragonAdapter adapter,
                          LedgerStore ledger,
                          CooldownRegistry cooldowns,
                          StalenessPolicy staleness,
                          Clock clock) {
        this.adapter   = Objects.requireNonNull(adapter, "adapter");
        this.ledger    = Objects.requireNonNull(ledger, "ledger");
        this.cooldowns = Objects.requireNonNull(cooldowns, "cooldowns");
        this.staleness = Objects.requireNonNull(staleness, "staleness");
        this.clock     = Objects.requireNonNull(clock, "clock");
    }

    // ------------------------------------------------------------------------------------- API

    /** Restore the dragon at its last-known coordinates. */
    public RestoreResult restoreAtLastKnown(UUID entityUuid, UUID actor, boolean adminBypass) {
        Optional<DragonAdapter.DragonSnapshot> snapshot = ledger.latest(entityUuid);
        if (snapshot.isEmpty()) return RestoreResult.failure(RestoreResult.Reasons.NO_SNAPSHOT);

        if (!adminBypass && !cooldowns.check(actor)) {
            return RestoreResult.failure(RestoreResult.Reasons.COOLDOWN);
        }

        DragonAdapter.DragonSnapshot snap = snapshot.get();
        if (!areCoordsValid(snap)) {
            // Fall back to owner location if we can.
            return owningFallback(snap, actor, adminBypass, /*alreadyCooldownChecked=*/true);
        }

        return doRestore(snap, actor, snap.dimensionKey(), snap.posX(), snap.posY(), snap.posZ(), null);
    }

    /** Restore the dragon at explicit coordinates. */
    public RestoreResult restoreAtCoords(UUID entityUuid,
                                         String dimensionKey,
                                         double x, double y, double z,
                                         UUID actor,
                                         boolean adminBypass) {
        Optional<DragonAdapter.DragonSnapshot> snapshot = ledger.latest(entityUuid);
        if (snapshot.isEmpty()) return RestoreResult.failure(RestoreResult.Reasons.NO_SNAPSHOT);

        if (!adminBypass && !cooldowns.check(actor)) {
            return RestoreResult.failure(RestoreResult.Reasons.COOLDOWN);
        }
        return doRestore(snapshot.get(), actor, dimensionKey, x, y, z, null);
    }

    /** Restore at the owner's current location (via {@link DragonAdapter#teleportTo}). */
    public RestoreResult restoreToOwner(UUID entityUuid, UUID actor, boolean adminBypass) {
        Optional<DragonAdapter.DragonSnapshot> snapshot = ledger.latest(entityUuid);
        if (snapshot.isEmpty()) return RestoreResult.failure(RestoreResult.Reasons.NO_SNAPSHOT);

        if (!adminBypass && !cooldowns.check(actor)) {
            return RestoreResult.failure(RestoreResult.Reasons.COOLDOWN);
        }
        return restoreToOwnerInternal(snapshot.get(), actor, /*extraWarning=*/null);
    }

    /**
     * Restore every dragon owned by {@code ownerUuid}. Each child failure is aggregated into
     * the report instead of short-circuiting. Cooldowns are NOT enforced for bulk operations
     * (this is the admin path).
     */
    public BulkRestoreReport restoreAll(UUID ownerUuid, UUID actor) {
        List<DragonAdapter.DragonSnapshot> owned = ledger.byOwner(ownerUuid);
        List<BulkRestoreReport.Entry> entries = new ArrayList<>(owned.size());
        int ok = 0;
        for (DragonAdapter.DragonSnapshot snap : owned) {
            RestoreResult result;
            if (areCoordsValid(snap)) {
                result = doRestore(snap, actor, snap.dimensionKey(),
                        snap.posX(), snap.posY(), snap.posZ(), null);
            } else {
                result = restoreToOwnerInternal(snap, actor, RestoreResult.Warnings.OWNER_FALLBACK);
            }
            if (result.ok()) ok++;
            entries.add(new BulkRestoreReport.Entry(snap.entityUuid(), result));
        }
        return new BulkRestoreReport(ownerUuid, owned.size(), ok, entries);
    }

    // -------------------------------------------------------------------------------- internal

    private RestoreResult owningFallback(DragonAdapter.DragonSnapshot snap,
                                         UUID actor,
                                         boolean adminBypass,
                                         boolean alreadyCooldownChecked) {
        if (!alreadyCooldownChecked && !adminBypass && !cooldowns.check(actor)) {
            return RestoreResult.failure(RestoreResult.Reasons.COOLDOWN);
        }
        return restoreToOwnerInternal(snap, actor, RestoreResult.Warnings.OWNER_FALLBACK);
    }

    private RestoreResult restoreToOwnerInternal(DragonAdapter.DragonSnapshot snap,
                                                 UUID actor,
                                                 String extraWarning) {
        Optional<UUID> owner = snap.ownerUuid();
        if (owner.isEmpty()) {
            return RestoreResult.failure(RestoreResult.Reasons.NO_OWNER);
        }
        // Spawn at last-known coords first (we need a position), then teleport.
        // If last-known coords are invalid we fall back to (0, 64, 0) in the snapshot dimension.
        String dim = snap.dimensionKey();
        double x = snap.posX(), y = snap.posY(), z = snap.posZ();
        if (!areCoordsValid(snap)) {
            x = 0; y = 64; z = 0;
        }
        RestoreResult initial = doRestore(snap, actor, dim, x, y, z, extraWarning);
        if (!initial.ok()) return initial;

        UUID newUuid = initial.newEntityUuid().orElseThrow();
        boolean tpOk = adapter.teleportTo(newUuid, owner.get());
        if (!tpOk) {
            // Restore stuck; combine warnings.
            String warn = mergeWarnings(initial.warning(), RestoreResult.Warnings.TELEPORT_FAILED);
            return new RestoreResult(true, Optional.of(newUuid), null, warn);
        }
        return initial;
    }

    private RestoreResult doRestore(DragonAdapter.DragonSnapshot snap,
                                    UUID actor,
                                    String dimensionKey,
                                    double x, double y, double z,
                                    String extraWarning) {
        Optional<UUID> spawned = adapter.restoreFromSnapshot(snap, dimensionKey, x, y, z);
        if (spawned.isEmpty()) {
            return RestoreResult.failure(RestoreResult.Reasons.ADAPTER_FAILED);
        }
        UUID newUuid = spawned.get();

        // Side-effects: status, event, persistence flag.
        ledger.setStatus(newUuid, LedgerStore.Status.RESTORED);

        UUID adminAttribution = actor == null ? CONSOLE_ADMIN : actor;
        ledger.appendEvent(new DragonEvent.Restored(
                newUuid, clock.millis(), adminAttribution, dimensionKey, x, y, z));

        String warning = extraWarning;
        if (staleness.shouldWarn(snap)) {
            warning = mergeWarnings(warning, RestoreResult.Warnings.STALE_SNAPSHOT);
        }

        boolean pinned;
        try {
            pinned = adapter.setPersistenceRequired(newUuid, true);
        } catch (RuntimeException ex) {
            pinned = false;
        }
        if (!pinned) {
            warning = mergeWarnings(warning, RestoreResult.Warnings.PERSISTENCE_FAILED);
        }

        return warning == null
                ? RestoreResult.success(newUuid)
                : RestoreResult.successWithWarning(newUuid, warning);
    }

    private static boolean areCoordsValid(DragonAdapter.DragonSnapshot snap) {
        double x = snap.posX(), y = snap.posY(), z = snap.posZ();
        if (Double.isNaN(x) || Double.isNaN(y) || Double.isNaN(z)) return false;
        if (Double.isInfinite(x) || Double.isInfinite(y) || Double.isInfinite(z)) return false;
        // y in (worldMin .. worldMax) — be liberal to allow 1.17+ extended ranges.
        if (y < -512 || y > 1024) return false;
        String dim = snap.dimensionKey();
        return dim != null && !dim.isBlank();
    }

    private static String mergeWarnings(String existing, String add) {
        if (existing == null || existing.isBlank()) return add;
        if (existing.contains(add)) return existing;
        return existing + "," + add;
    }

    // -------------------------------------------------------------------------------- exposed

    public CooldownRegistry cooldowns() { return cooldowns; }
    public StalenessPolicy  staleness() { return staleness; }
}
