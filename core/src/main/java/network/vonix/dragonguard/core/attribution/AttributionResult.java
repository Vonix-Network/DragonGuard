package network.vonix.dragonguard.core.attribution;

import java.util.UUID;

/**
 * Outcome of {@link AttributionResolver#resolve}. Sealed so the loader / event
 * logger can exhaustively switch on the variant.
 *
 * Every variant carries:
 *  - {@code actorUuid}  — uuid of the responsible PLAYER (or {@code null} for natural/unknown)
 *  - {@code sentinel}   — synthetic identifier of the originating entity, shape
 *                         "#mob:&lt;entityTypeKey&gt;"; useful when actorUuid is absent
 *  - {@code chainDepth} — how many hops of recursion / chain traversal it took to reach
 *                         this conclusion (0 for direct, &gt;0 for projectile / nbt chains)
 */
public sealed interface AttributionResult {

    UUID actorUuid();
    String sentinel();
    int chainDepth();

    /** True if {@link #actorUuid()} identifies a real player and is non-null. */
    default boolean hasPlayerActor() { return actorUuid() != null; }

    /** Human-readable variant tag — convenient for logging. */
    String kind();

    record Rider        (UUID actorUuid, String sentinel, int chainDepth) implements AttributionResult {
        public String kind() { return "RIDER"; }
    }
    record Owner        (UUID actorUuid, String sentinel, int chainDepth) implements AttributionResult {
        public String kind() { return "OWNER"; }
    }
    record Projectile   (UUID actorUuid, String sentinel, int chainDepth) implements AttributionResult {
        public String kind() { return "PROJECTILE"; }
    }
    record Indirect     (UUID actorUuid, String sentinel, int chainDepth) implements AttributionResult {
        public String kind() { return "INDIRECT"; }
    }
    record Tamer        (UUID actorUuid, String sentinel, int chainDepth) implements AttributionResult {
        public String kind() { return "TAMER"; }
    }
    record NaturalSpawn (String sentinel, int chainDepth) implements AttributionResult {
        public UUID actorUuid() { return null; }
        public String kind() { return "NATURAL_SPAWN"; }
    }
    record NaturalRaid  (String sentinel, int chainDepth) implements AttributionResult {
        public UUID actorUuid() { return null; }
        public String kind() { return "NATURAL_RAID"; }
    }
    record Unknown      (String sentinel, int chainDepth) implements AttributionResult {
        public UUID actorUuid() { return null; }
        public String kind() { return "UNKNOWN"; }
    }

    /** Build the canonical sentinel string for a given entity-type key. */
    static String sentinelFor(String entityTypeKey) {
        return "#mob:" + (entityTypeKey == null ? "<null>" : entityTypeKey);
    }
}
