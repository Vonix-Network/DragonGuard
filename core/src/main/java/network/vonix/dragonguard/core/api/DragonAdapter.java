// api/DragonAdapter.java — loader provides this; core consumes it via reflection-FREE interface
package network.vonix.dragonguard.core.api;

import java.util.Optional;
import java.util.UUID;
import java.util.List;

/**
 * Adapter the Forge loader provides to the core engine.
 * Core code NEVER imports net.minecraft.* — only this interface.
 * Loader implementation lives in mc-1.18.2/forge/.../adapter/.
 */
public interface DragonAdapter {

    /** Snapshot of a live or stored dragon. Loader serializes/deserializes NBT to this shape. */
    record DragonSnapshot(
        UUID entityUuid,
        String entityTypeKey,          // e.g. "isleofberk:night_fury"
        String displayName,            // custom name or default
        Optional<UUID> ownerUuid,
        Optional<String> ownerName,
        String dimensionKey,           // e.g. "minecraft:overworld"
        double posX, double posY, double posZ,
        long chunkX, long chunkZ,
        float health, float maxHealth,
        byte[] nbtBlob,                // full SNBT-encoded entity NBT, opaque to core
        long snapshotEpochMs
    ) {}

    /** Return all currently-loaded dragons across all dimensions. */
    List<DragonSnapshot> listLoadedDragons();

    /** Look up a dragon by entity UUID across all loaded dimensions. Empty if not loaded. */
    Optional<DragonSnapshot> findLoaded(UUID entityUuid);

    /** Snapshot a single loaded dragon now. Empty if entity not loaded. */
    Optional<DragonSnapshot> snapshotNow(UUID entityUuid);

    /**
     * Restore a dragon at the given position from a stored snapshot.
     * Returns the new entity UUID on success (may differ from snapshot.entityUuid
     * if entity-uuid collision). Empty on failure.
     */
    Optional<UUID> restoreFromSnapshot(DragonSnapshot snapshot,
                                        String targetDimensionKey,
                                        double x, double y, double z);

    /**
     * Force PersistenceRequired=true on a loaded dragon (defeats vanilla & LetMeDespawn culling).
     * Returns true if entity was found and flag set.
     */
    boolean setPersistenceRequired(UUID entityUuid, boolean required);

    /** Look up offline player name. Returns "&lt;unknown&gt;" if unresolvable. */
    String resolvePlayerName(UUID playerUuid);

    /** Teleport entity to player. Returns true on success. */
    boolean teleportTo(UUID entityUuid, UUID targetPlayerUuid);

    /** Teleport entity to coords in a dimension. */
    boolean teleportToCoords(UUID entityUuid, String dimensionKey, double x, double y, double z);

    /** True if the entity type key looks like a dragon (e.g. matches a configured species pattern). */
    boolean isDragonEntityType(String entityTypeKey);

    /** Path to the server world directory (where DB + backups live). */
    java.nio.file.Path worldDir();
}
