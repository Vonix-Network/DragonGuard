package network.vonix.dragonguard.core.restore;

import network.vonix.dragonguard.core.api.DragonAdapter;

import java.time.Clock;
import java.time.Duration;

/**
 * Decides whether a stored {@link DragonAdapter.DragonSnapshot} is "stale" relative to a
 * configured maximum age. Stale snapshots are still restorable but get a warning attached
 * to the {@link RestoreResult} so callers can surface it to the operator.
 */
public final class StalenessPolicy {

    private final Duration maxAge;
    private final boolean warnEnabled;
    private final Clock clock;

    public StalenessPolicy(int maxAgeDays, boolean warnEnabled) {
        this(maxAgeDays, warnEnabled, Clock.systemUTC());
    }

    public StalenessPolicy(int maxAgeDays, boolean warnEnabled, Clock clock) {
        if (maxAgeDays < 0) throw new IllegalArgumentException("maxAgeDays must be >= 0");
        this.maxAge = Duration.ofDays(maxAgeDays);
        this.warnEnabled = warnEnabled;
        this.clock = clock;
    }

    /** True if {@code snapshot.snapshotEpochMs} is older than the configured max age. */
    public boolean isStale(DragonAdapter.DragonSnapshot snapshot) {
        if (snapshot == null) return false;
        long age = clock.millis() - snapshot.snapshotEpochMs();
        return age > maxAge.toMillis();
    }

    /** Whether a stale snapshot should produce a warning on a successful restore. */
    public boolean shouldWarn(DragonAdapter.DragonSnapshot snapshot) {
        return warnEnabled && isStale(snapshot);
    }

    public Duration maxAge() {
        return maxAge;
    }
}
