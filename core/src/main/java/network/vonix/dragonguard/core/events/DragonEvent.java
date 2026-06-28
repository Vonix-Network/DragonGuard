// events/DragonEvent.java — sealed record-of-records pattern
package network.vonix.dragonguard.core.events;

import java.util.UUID;

/**
 * Sealed hierarchy of dragon lifecycle and admin-action events.
 *
 * <p>Every permitted record carries the affected {@link #entityUuid()} and the
 * {@link #epochMs()} the event occurred at. Storage layers serialize each variant
 * to the {@code event_kind} + {@code payload_json} columns.
 */
public sealed interface DragonEvent permits
    DragonEvent.Tamed, DragonEvent.Joined, DragonEvent.Despawned,
    DragonEvent.Died, DragonEvent.Restored, DragonEvent.Renamed,
    DragonEvent.OwnerChanged, DragonEvent.PersistenceForced,
    DragonEvent.AdminAction {

    /** Entity UUID of the dragon this event is about. */
    UUID entityUuid();

    /** Wall-clock timestamp (epoch milliseconds) the event was recorded at. */
    long epochMs();

    /** Dragon was tamed by a player. */
    record Tamed(UUID entityUuid, long epochMs, UUID ownerUuid, String species)         implements DragonEvent {}
    /** Dragon entered the world (chunk-load / spawn). */
    record Joined(UUID entityUuid, long epochMs, String dimension, double x, double y, double z) implements DragonEvent {}
    /** Dragon despawned or went missing. */
    record Despawned(UUID entityUuid, long epochMs, String reason, String lastDimension,
                     double lastX, double lastY, double lastZ)                          implements DragonEvent {}
    /** Dragon died. */
    record Died(UUID entityUuid, long epochMs, String causeKey, UUID killerUuid)         implements DragonEvent {}
    /** Dragon was restored from a stored snapshot by an admin. */
    record Restored(UUID entityUuid, long epochMs, UUID adminUuid, String dimension,
                    double x, double y, double z)                                       implements DragonEvent {}
    /** Dragon display name was changed. */
    record Renamed(UUID entityUuid, long epochMs, String oldName, String newName)       implements DragonEvent {}
    /** Ownership transfer between two players. */
    record OwnerChanged(UUID entityUuid, long epochMs, UUID fromOwner, UUID toOwner)    implements DragonEvent {}
    /** {@code PersistenceRequired} flag was toggled. */
    record PersistenceForced(UUID entityUuid, long epochMs, boolean required)           implements DragonEvent {}
    /** Catch-all admin action with free-form detail. */
    record AdminAction(UUID entityUuid, long epochMs, UUID adminUuid, String action,
                       String detail)                                                   implements DragonEvent {}
}
