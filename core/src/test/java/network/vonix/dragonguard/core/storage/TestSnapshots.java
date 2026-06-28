package network.vonix.dragonguard.core.storage;

import network.vonix.dragonguard.core.api.DragonAdapter;

import java.util.Optional;
import java.util.UUID;

/** Tiny in-memory builder for {@link DragonAdapter.DragonSnapshot}s in tests. */
final class TestSnapshots {
    private TestSnapshots() {}

    static DragonAdapter.DragonSnapshot live(UUID entity, UUID owner, String species, double x, double y, double z) {
        long now = System.currentTimeMillis();
        return new DragonAdapter.DragonSnapshot(
                entity,
                species,
                "Toothless",
                owner == null ? Optional.empty() : Optional.of(owner),
                owner == null ? Optional.empty() : Optional.of("hiccup"),
                "minecraft:overworld",
                x, y, z,
                (long) (x / 16), (long) (z / 16),
                20f, 20f,
                new byte[]{1, 2, 3, 4, 5},
                now);
    }
}
