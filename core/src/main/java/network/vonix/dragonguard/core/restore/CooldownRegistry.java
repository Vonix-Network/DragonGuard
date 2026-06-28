package network.vonix.dragonguard.core.restore;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory per-player cooldown registry for non-admin (player-issued) restore commands.
 *
 * <p>Admin-bypass callers are expected to skip {@link #check(UUID)} entirely. The registry
 * is intentionally process-local: cooldowns reset across server restarts, matching the
 * spec for /dragon recall family semantics.
 */
public final class CooldownRegistry {

    private final Duration cooldown;
    private final java.time.Clock clock;
    private final Map<UUID, Long> nextAllowedEpochMs = new ConcurrentHashMap<>();

    public CooldownRegistry(Duration cooldown) {
        this(cooldown, java.time.Clock.systemUTC());
    }

    public CooldownRegistry(Duration cooldown, java.time.Clock clock) {
        if (cooldown == null || cooldown.isNegative()) {
            throw new IllegalArgumentException("cooldown must be non-null and non-negative");
        }
        this.cooldown = cooldown;
        this.clock = clock;
    }

    /** Seconds remaining on the player's cooldown, or 0 if ready. */
    public long remainingSeconds(UUID playerUuid) {
        Long next = nextAllowedEpochMs.get(playerUuid);
        if (next == null) return 0;
        long delta = next - clock.millis();
        return delta <= 0 ? 0 : Math.max(1, delta / 1000);
    }

    /** True iff the player is currently free of cooldown. */
    public boolean isReady(UUID playerUuid) {
        return remainingSeconds(playerUuid) == 0;
    }

    /**
     * Atomic check-and-arm. Returns true if the player was ready (and the cooldown is now armed);
     * false if they were still locked out (cooldown left untouched).
     */
    public boolean check(UUID playerUuid) {
        long now = clock.millis();
        long armed = now + cooldown.toMillis();
        boolean[] acquired = new boolean[]{false};
        nextAllowedEpochMs.compute(playerUuid, (k, existing) -> {
            if (existing == null || existing <= now) {
                acquired[0] = true;
                return armed;
            }
            return existing;
        });
        return acquired[0];
    }

    /** Force-clear a player's cooldown (e.g. admin reset). */
    public void clear(UUID playerUuid) {
        nextAllowedEpochMs.remove(playerUuid);
    }

    /** Wipe all cooldowns (used by tests + admin reload). */
    public void clearAll() {
        nextAllowedEpochMs.clear();
    }

    public Duration cooldown() {
        return cooldown;
    }

    /** Used by callers that want to compute next-allowed without arming. */
    public Instant nextAllowed(UUID playerUuid) {
        Long next = nextAllowedEpochMs.get(playerUuid);
        return next == null ? Instant.EPOCH : Instant.ofEpochMilli(next);
    }
}
