package network.vonix.dragonguard.core.restore;

import network.vonix.dragonguard.core.api.DragonAdapter;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Test double for {@link DragonAdapter}: scripted snapshot lookups, controllable
 * restore-success boolean, recorded persistence-flag + teleport calls.
 */
class FakeAdapter implements DragonAdapter {

    boolean nextRestoreSucceeds = true;
    /** When set, the adapter returns this UUID from {@code restoreFromSnapshot}. Else a fresh random one. */
    UUID forcedNewUuid;
    boolean persistenceFlagSucceeds = true;
    boolean teleportSucceeds = true;
    boolean throwOnPersistence = false;

    final List<RestoreCall>     restoreCalls    = new ArrayList<>();
    final List<PersistenceCall> persistenceCalls = new ArrayList<>();
    final List<TeleportCall>    teleportCalls    = new ArrayList<>();

    record RestoreCall(UUID source, String dim, double x, double y, double z) {}
    record PersistenceCall(UUID entity, boolean required) {}
    record TeleportCall(UUID entity, UUID player) {}

    @Override public List<DragonSnapshot> listLoadedDragons() { return List.of(); }
    @Override public Optional<DragonSnapshot> findLoaded(UUID entityUuid) { return Optional.empty(); }
    @Override public Optional<DragonSnapshot> snapshotNow(UUID entityUuid) { return Optional.empty(); }

    @Override
    public Optional<UUID> restoreFromSnapshot(DragonSnapshot snapshot,
                                              String targetDimensionKey,
                                              double x, double y, double z) {
        restoreCalls.add(new RestoreCall(snapshot.entityUuid(), targetDimensionKey, x, y, z));
        if (!nextRestoreSucceeds) return Optional.empty();
        return Optional.of(forcedNewUuid != null ? forcedNewUuid : UUID.randomUUID());
    }

    @Override
    public boolean setPersistenceRequired(UUID entityUuid, boolean required) {
        if (throwOnPersistence) throw new RuntimeException("boom");
        persistenceCalls.add(new PersistenceCall(entityUuid, required));
        return persistenceFlagSucceeds;
    }

    @Override public String resolvePlayerName(UUID playerUuid) { return "tester"; }

    @Override
    public boolean teleportTo(UUID entityUuid, UUID targetPlayerUuid) {
        teleportCalls.add(new TeleportCall(entityUuid, targetPlayerUuid));
        return teleportSucceeds;
    }

    @Override
    public boolean teleportToCoords(UUID entityUuid, String dimensionKey, double x, double y, double z) {
        return true;
    }

    @Override public boolean isDragonEntityType(String entityTypeKey) { return true; }
    @Override public Path worldDir() { return Paths.get("."); }
}
