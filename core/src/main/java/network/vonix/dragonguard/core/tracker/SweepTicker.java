package network.vonix.dragonguard.core.tracker;

import network.vonix.dragonguard.core.api.DragonAdapter;
import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.api.LedgerStore;
import network.vonix.dragonguard.core.events.DragonEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Scheduled state-machine that reconciles the {@link LedgerStore} with the
 * adapter's loaded-entity snapshot.
 *
 * <p>One sweep does three things, in order:
 * <ol>
 *   <li>For every loaded entity that {@link DragonAdapter#isDragonEntityType(String)}
 *       accepts: upsert into the ledger and pin {@link LedgerStore.Status#LIVE}.</li>
 *   <li>For every dragon we've tracked previously this session that is no longer
 *       in the loaded set: mark it LOST and append
 *       {@link DragonEvent.Despawned} with last-known coords.</li>
 *   <li>Returns a {@link SweepResult} of counts; never throws.</li>
 * </ol>
 *
 * <p>Per-dragon exceptions are caught and logged; one rotten entity does not
 * abort the rest of the sweep.
 *
 * <p>Also implements {@link TamingListener} so the loader can push tame events
 * directly into the tracker without an extra glue object.
 */
public final class SweepTicker implements TamingListener, AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger("network.vonix.dragonguard.tracker");

    private final DragonAdapter adapter;
    private final LedgerStore ledger;
    private final TrackingPolicy policy;

    /** Mirror of dragons we've observed LIVE in this session, keyed by entity UUID. */
    private final Map<UUID, DragonSnapshot> known = new HashMap<>();
    /** Serializes sweeps against onTamed and against each other. */
    private final ReentrantLock lock = new ReentrantLock();

    private ScheduledExecutorService executor;
    private ScheduledFuture<?> scheduledHandle;
    private volatile boolean started;

    public SweepTicker(DragonAdapter adapter, LedgerStore ledger, TrackingPolicy policy) {
        this.adapter = Objects.requireNonNull(adapter, "adapter");
        this.ledger  = Objects.requireNonNull(ledger, "ledger");
        this.policy  = Objects.requireNonNull(policy, "policy");
    }

    /** Convenience: build with default policy (300s interval). */
    public SweepTicker(DragonAdapter adapter, LedgerStore ledger) {
        this(adapter, ledger, TrackingPolicy.defaults());
    }

    // ------------------------------------------------------------------ lifecycle

    /**
     * Spin up the executor and schedule the recurring sweep. Idempotent — calling
     * twice is a no-op.
     */
    public synchronized void start() {
        if (started) {
            LOG.debug("SweepTicker.start() called while already running, ignoring");
            return;
        }
        this.executor = Executors.newSingleThreadScheduledExecutor(namedFactory("dragonguard-tracker"));
        long initial  = Math.max(0, policy.initialDelay().toMillis());
        long interval = Math.max(1, policy.sweepInterval().toMillis());
        this.scheduledHandle = executor.scheduleAtFixedRate(
                this::sweepSwallow, initial, interval, TimeUnit.MILLISECONDS);
        this.started = true;
        LOG.info("SweepTicker started (interval={}ms, initialDelay={}ms)", interval, initial);
    }

    /**
     * Cancel future sweeps and shut the executor down cleanly. Safe to call when
     * never started.
     */
    public synchronized void stop() {
        if (!started) return;
        try {
            if (scheduledHandle != null) scheduledHandle.cancel(false);
            executor.shutdown();
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                LOG.warn("SweepTicker executor didn't terminate in 5s, forcing shutdownNow");
                executor.shutdownNow();
            }
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        } finally {
            scheduledHandle = null;
            executor = null;
            started = false;
            LOG.info("SweepTicker stopped");
        }
    }

    @Override
    public void close() {
        stop();
    }

    /** Whether {@link #start()} has succeeded and {@link #stop()} hasn't fired yet. */
    public boolean isRunning() {
        return started;
    }

    // ------------------------------------------------------------------ sweep

    /**
     * Run a single sweep synchronously on the calling thread. Intended for tests,
     * /dragonadmin debug commands, and the post-load priming pass. Thread-safe vs.
     * scheduled sweeps.
     */
    public SweepResult runOnce() {
        lock.lock();
        try {
            return doSweep();
        } finally {
            lock.unlock();
        }
    }

    private void sweepSwallow() {
        try {
            runOnce();
        } catch (Throwable t) {
            // Defensive: scheduleAtFixedRate cancels the schedule if the task throws.
            LOG.error("Scheduled sweep threw — swallowing to keep tracker alive", t);
        }
    }

    private SweepResult doSweep() {
        final List<DragonSnapshot> loaded;
        try {
            loaded = adapter.listLoadedDragons();
        } catch (Throwable t) {
            LOG.error("adapter.listLoadedDragons() failed — skipping sweep", t);
            return SweepResult.empty();
        }
        if (loaded == null) {
            LOG.warn("adapter.listLoadedDragons() returned null — treating as empty");
            return reconcile(List.of());
        }
        return reconcile(loaded);
    }

    private SweepResult reconcile(List<DragonSnapshot> loaded) {
        AtomicInteger newlyTracked = new AtomicInteger();
        AtomicInteger refreshed    = new AtomicInteger();
        AtomicInteger markedLost   = new AtomicInteger();
        AtomicInteger skipped      = new AtomicInteger();
        AtomicInteger errors       = new AtomicInteger();

        Set<UUID> loadedUuids = new HashSet<>(loaded.size());

        for (DragonSnapshot snap : loaded) {
            if (snap == null) { errors.incrementAndGet(); continue; }
            try {
                if (!isDragon(snap)) {
                    skipped.incrementAndGet();
                    continue;
                }
                loadedUuids.add(snap.entityUuid());
                boolean wasKnown = known.containsKey(snap.entityUuid());

                ledger.upsert(snap);
                ledger.setStatus(snap.entityUuid(), LedgerStore.Status.LIVE);
                known.put(snap.entityUuid(), snap);

                if (wasKnown) {
                    refreshed.incrementAndGet();
                } else {
                    newlyTracked.incrementAndGet();
                }
            } catch (Throwable t) {
                errors.incrementAndGet();
                LOG.warn("Sweep failed for dragon {} ({}): {}",
                        safeUuid(snap), safeType(snap), t.toString(), t);
            }
        }

        // Mark-lost pass: anything we used to track that's no longer loaded.
        Set<UUID> vanished = new HashSet<>(known.keySet());
        vanished.removeAll(loadedUuids);
        for (UUID gone : vanished) {
            DragonSnapshot last = known.get(gone);
            try {
                ledger.setStatus(gone, LedgerStore.Status.LOST);
                ledger.appendEvent(new DragonEvent.Despawned(
                        gone,
                        System.currentTimeMillis(),
                        "vanished-from-loaded-set",
                        last != null ? last.dimensionKey() : "<unknown>",
                        last != null ? last.posX() : 0.0,
                        last != null ? last.posY() : 0.0,
                        last != null ? last.posZ() : 0.0
                ));
                known.remove(gone);
                markedLost.incrementAndGet();
            } catch (Throwable t) {
                errors.incrementAndGet();
                LOG.warn("Failed to mark dragon {} LOST: {}", gone, t.toString(), t);
            }
        }

        SweepResult result = new SweepResult(
                loaded.size(),
                newlyTracked.get(),
                refreshed.get(),
                markedLost.get(),
                skipped.get(),
                errors.get()
        );
        LOG.debug("sweep {}", result);
        return result;
    }

    // ------------------------------------------------------------------ taming

    @Override
    public void onTamed(UUID dragonUuid, UUID ownerUuid) {
        Objects.requireNonNull(dragonUuid, "dragonUuid");
        Objects.requireNonNull(ownerUuid, "ownerUuid");
        lock.lock();
        try {
            Optional<DragonSnapshot> maybe;
            try {
                maybe = adapter.snapshotNow(dragonUuid);
            } catch (Throwable t) {
                LOG.warn("adapter.snapshotNow({}) threw on tame event: {}", dragonUuid, t.toString(), t);
                maybe = Optional.empty();
            }

            String species = "<unknown>";
            if (maybe.isPresent()) {
                DragonSnapshot snap = maybe.get();
                species = snap.entityTypeKey();
                try {
                    ledger.upsert(snap);
                    ledger.setStatus(dragonUuid, LedgerStore.Status.LIVE);
                    known.put(dragonUuid, snap);
                } catch (Throwable t) {
                    LOG.warn("Ledger upsert failed during onTamed({}): {}", dragonUuid, t.toString(), t);
                }
            } else {
                LOG.warn("onTamed({}) but adapter has no snapshot — emitting event without upsert", dragonUuid);
            }

            try {
                ledger.appendEvent(new DragonEvent.Tamed(
                        dragonUuid, System.currentTimeMillis(), ownerUuid, species));
            } catch (Throwable t) {
                LOG.warn("Failed to append Tamed event for {}: {}", dragonUuid, t.toString(), t);
            }
        } finally {
            lock.unlock();
        }
    }

    // ------------------------------------------------------------------ helpers

    private boolean isDragon(DragonSnapshot snap) {
        String key = snap.entityTypeKey();
        Set<String> allow = policy.speciesAllowlist();
        if (allow != null && !allow.isEmpty()) {
            return allow.contains(key);
        }
        return adapter.isDragonEntityType(key);
    }

    private static String safeUuid(DragonSnapshot s) {
        return s == null || s.entityUuid() == null ? "<null>" : s.entityUuid().toString();
    }

    private static String safeType(DragonSnapshot s) {
        return s == null ? "<null>" : String.valueOf(s.entityTypeKey());
    }

    private static ThreadFactory namedFactory(String name) {
        return r -> {
            Thread t = new Thread(r, name);
            t.setDaemon(true);
            return t;
        };
    }
}
