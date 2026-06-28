package network.vonix.dragonguard.core.tracker;

import java.time.Duration;

/**
 * Pluggable policy knob set the sweep consults. Config module will provide a real
 * impl; tests use lambdas or a small anonymous class.
 */
public interface TrackingPolicy {

    /** How often the scheduled sweep fires. */
    Duration sweepInterval();

    /** Initial delay before the first sweep after {@code start()}. */
    default Duration initialDelay() {
        return sweepInterval();
    }

    /**
     * If non-empty, ONLY entity type keys in this allowlist count as dragons —
     * overrides whatever the adapter's {@code isDragonEntityType} would say.
     * Empty/null collection means "defer to adapter".
     */
    default java.util.Set<String> speciesAllowlist() {
        return java.util.Set.of();
    }

    /** Default policy: 300s interval, defer-to-adapter species check. */
    static TrackingPolicy defaults() {
        return () -> Duration.ofSeconds(300);
    }

    /** Convenience constructor for tests / config glue. */
    static TrackingPolicy of(Duration interval) {
        java.util.Objects.requireNonNull(interval, "interval");
        return () -> interval;
    }
}
