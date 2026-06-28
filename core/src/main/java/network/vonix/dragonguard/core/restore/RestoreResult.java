package network.vonix.dragonguard.core.restore;

import java.util.Optional;
import java.util.UUID;

/**
 * Outcome of a single restore attempt.
 *
 * @param ok            {@code true} iff the dragon was successfully rehydrated
 * @param newEntityUuid uuid the loader assigned to the freshly-spawned entity (only set when {@code ok})
 * @param reason        machine-readable failure code when {@code !ok}; {@code null} on success
 * @param warning       non-fatal advisory (e.g. {@code "stale-snapshot"}); may be set on success too
 */
public record RestoreResult(
        boolean ok,
        Optional<UUID> newEntityUuid,
        String reason,
        String warning
) {
    public static RestoreResult success(UUID newUuid) {
        return new RestoreResult(true, Optional.of(newUuid), null, null);
    }

    public static RestoreResult successWithWarning(UUID newUuid, String warning) {
        return new RestoreResult(true, Optional.of(newUuid), null, warning);
    }

    public static RestoreResult failure(String reason) {
        return new RestoreResult(false, Optional.empty(), reason, null);
    }

    /** Common failure reason codes. */
    public static final class Reasons {
        public static final String NO_SNAPSHOT       = "no-snapshot";
        public static final String COOLDOWN          = "cooldown";
        public static final String ADAPTER_FAILED    = "adapter-failed";
        public static final String INVALID_COORDS    = "invalid-coords";
        public static final String NO_OWNER          = "no-owner";
        private Reasons() {}
    }

    /** Common warning codes. */
    public static final class Warnings {
        public static final String STALE_SNAPSHOT     = "stale-snapshot";
        public static final String TELEPORT_FAILED    = "teleport-failed";
        public static final String PERSISTENCE_FAILED = "persistence-flag-failed";
        public static final String OWNER_FALLBACK     = "owner-fallback-used";
        private Warnings() {}
    }
}
