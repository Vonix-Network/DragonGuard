// api/PermsBackend.java
package network.vonix.dragonguard.core.api;

import java.util.UUID;

/**
 * Permission resolution contract. Implemented by the perms module (subagent G),
 * backed by LuckPerms when available and the vanilla op-level otherwise.
 */
public interface PermsBackend {
    /** Check if player has the permission node. Op-level fallback decides for non-LP. */
    boolean hasPermission(UUID playerUuid, String node);

    /** Resolve user's op level (vanilla 0-4). */
    int opLevel(UUID playerUuid);

    /** True if LuckPerms is available + connected. */
    boolean isLuckPermsActive();
}
