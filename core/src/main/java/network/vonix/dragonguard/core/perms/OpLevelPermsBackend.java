package network.vonix.dragonguard.core.perms;

import network.vonix.dragonguard.core.api.PermsBackend;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.UUID;

/**
 * Permission backend that resolves permissions purely from vanilla op level.
 *
 * <p>Tier mapping (applied per-call against {@link PermsConfig}):
 * <ul>
 *   <li>op &ge; {@code defaultOpLevel} → implicit {@code *} (everything)</li>
 *   <li>op &ge; {@code adminOpLevel}   → implicit {@code dragonguard.admin.*} and
 *       {@code dragonguard.bypass.*}</li>
 *   <li>op &ge; {@code playerOpLevel}  → implicit {@code dragonguard.player.*}</li>
 * </ul>
 *
 * <p>Wildcard implication is delegated to {@link PermissionNodes}, so an explicit check for
 * {@code dragonguard.admin.restore} honours the implicit {@code dragonguard.admin.*} grant.
 *
 * <p>{@link #isLuckPermsActive()} always returns {@code false}.
 */
public final class OpLevelPermsBackend implements PermsBackend {

    private final PermsConfig config;
    private final Function<UUID,Integer> opLookup;

    /**
     * @param config   tier thresholds (see {@link PermsConfig})
     * @param opLookup loader-supplied function from player UUID hash → op level.
     *                 The loader is responsible for mapping the {@code UUID} to a stable
     *                 int key (typically {@code uuid.hashCode()}).
     */
    public OpLevelPermsBackend(PermsConfig config, Function<UUID,Integer> opLookup) {
        this.config = Objects.requireNonNull(config, "config");
        this.opLookup = Objects.requireNonNull(opLookup, "opLookup");
    }

    @Override
    public boolean hasPermission(UUID playerUuid, String node) {
        if (playerUuid == null || node == null || node.isEmpty()) return false;
        int op = opLevel(playerUuid);
        for (String granted : impliedGrants(op)) {
            if (PermissionNodes.implies(granted, node)) return true;
        }
        return false;
    }

    @Override
    public int opLevel(UUID playerUuid) {
        if (playerUuid == null) return 0;
        Integer v = opLookup.apply(playerUuid);
        return v == null ? 0 : v;
    }

    @Override
    public boolean isLuckPermsActive() {
        return false;
    }

    /** Wildcard nodes a player of the given op level implicitly holds. */
    private List<String> impliedGrants(int op) {
        List<String> out = new ArrayList<>(4);
        if (op >= config.defaultOpLevel()) out.add("*");
        if (op >= config.adminOpLevel()) {
            out.add("dragonguard.admin.*");
            out.add("dragonguard.bypass.*");
        }
        if (op >= config.playerOpLevel()) out.add("dragonguard.player.*");
        return out;
    }
}
