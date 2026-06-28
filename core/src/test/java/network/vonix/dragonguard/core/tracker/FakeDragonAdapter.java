package network.vonix.dragonguard.core.tracker;

import network.vonix.dragonguard.core.api.DragonAdapter;
import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Test-only DragonAdapter. Loaded dragons are kept in an insertion-ordered map so
 * tests can predict iteration order. Type-key gating is a simple prefix check.
 */
class FakeDragonAdapter implements DragonAdapter {

    private final Map<UUID, DragonSnapshot> loaded = new LinkedHashMap<>();
    private final String dragonPrefix;
    boolean throwOnList = false;

    FakeDragonAdapter() { this("dragon:"); }
    FakeDragonAdapter(String dragonPrefix) { this.dragonPrefix = dragonPrefix; }

    void put(DragonSnapshot s) { loaded.put(s.entityUuid(), s); }
    void remove(UUID id)       { loaded.remove(id); }
    void clear()               { loaded.clear(); }

    @Override
    public List<DragonSnapshot> listLoadedDragons() {
        if (throwOnList) throw new RuntimeException("boom");
        return new ArrayList<>(loaded.values());
    }

    @Override
    public Optional<DragonSnapshot> findLoaded(UUID entityUuid) {
        return Optional.ofNullable(loaded.get(entityUuid));
    }

    @Override
    public Optional<DragonSnapshot> snapshotNow(UUID entityUuid) {
        return Optional.ofNullable(loaded.get(entityUuid));
    }

    @Override
    public Optional<UUID> restoreFromSnapshot(DragonSnapshot snapshot,
                                              String targetDimensionKey,
                                              double x, double y, double z) {
        return Optional.empty();
    }

    @Override
    public boolean setPersistenceRequired(UUID entityUuid, boolean required) { return false; }

    @Override
    public String resolvePlayerName(UUID playerUuid) { return "<unknown>"; }

    @Override
    public boolean teleportTo(UUID entityUuid, UUID targetPlayerUuid) { return false; }

    @Override
    public boolean teleportToCoords(UUID entityUuid, String dimensionKey, double x, double y, double z) { return false; }

    @Override
    public boolean isDragonEntityType(String entityTypeKey) {
        return entityTypeKey != null && entityTypeKey.startsWith(dragonPrefix);
    }

    @Override
    public Path worldDir() { return Paths.get("."); }
}
