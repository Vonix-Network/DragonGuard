package network.vonix.dragonguard.core.perms;

import network.vonix.dragonguard.core.api.PermsBackend;

import java.util.function.Function;
import java.util.UUID;

/**
 * Selects a {@link PermsBackend} at runtime.
 *
 * <p>When {@link PermsConfig#preferLuckPerms()} is {@code true} (default) the factory
 * attempts to bind {@link LuckPermsPermsBackend} via reflection. Any
 * {@link LuckPermsUnavailableException} (LP class missing, provider not registered,
 * reflective binding failure) is swallowed and the factory returns an
 * {@link OpLevelPermsBackend} instead.
 *
 * <p>When {@code preferLuckPerms=false} the factory unconditionally returns the op-level
 * backend — useful for tests or servers that want to ignore LP even if it's installed.
 */
public final class PermsBackendFactory {

    private PermsBackendFactory() {}

    /**
     * @param config   tier thresholds + LP-preference flag
     * @param opLookup loader-supplied function int → op level (see {@link OpLevelPermsBackend})
     * @return the active backend; never {@code null}
     */
    public static PermsBackend create(PermsConfig config, Function<UUID,Integer> opLookup) {
        if (config == null) throw new IllegalArgumentException("config is null");
        if (opLookup == null) throw new IllegalArgumentException("opLookup is null");

        if (config.preferLuckPerms()) {
            try {
                return new LuckPermsPermsBackend(opLookup);
            } catch (LuckPermsUnavailableException ignored) {
                // Expected on servers without LuckPerms — fall through.
            }
        }
        return new OpLevelPermsBackend(config, opLookup);
    }
}
