package network.vonix.dragonguard.core.perms;

import network.vonix.dragonguard.core.api.PermsBackend;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntFunction;

import static org.junit.jupiter.api.Assertions.*;

class OpLevelPermsBackendTest {

    private static IntFunction<Integer> ops(Map<UUID, Integer> table) {
        // Backend feeds us uuid.hashCode(); reverse-map via a precomputed hash table.
        Map<Integer, Integer> byHash = new HashMap<>();
        table.forEach((uuid, op) -> byHash.put(uuid.hashCode(), op));
        return key -> byHash.getOrDefault(key, 0);
    }

    private static PermsConfig defaultCfg() {
        // preferLuckPerms doesn't matter here; we instantiate OpLevel directly.
        return new PermsConfig(false, 4, 2, 4);
    }

    @Test
    void opAtLeast2GrantsPlayerStar() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Map<UUID, Integer> table = Map.of(a, 2, b, 1);
        PermsBackend backend = new OpLevelPermsBackend(defaultCfg(), ops(table));

        assertTrue(backend.hasPermission(a, "dragonguard.player.list"));
        assertTrue(backend.hasPermission(a, "dragonguard.player.recall"));
        // op 1 < playerOpLevel (2) → no player perms
        assertFalse(backend.hasPermission(b, "dragonguard.player.list"));
        // op 2 < adminOpLevel (4) → no admin perms
        assertFalse(backend.hasPermission(a, "dragonguard.admin.restore"));
    }

    @Test
    void opAtLeast4GrantsAdminStar() {
        UUID admin = UUID.randomUUID();
        PermsBackend backend = new OpLevelPermsBackend(defaultCfg(), ops(Map.of(admin, 4)));

        assertTrue(backend.hasPermission(admin, "dragonguard.admin.restore"));
        assertTrue(backend.hasPermission(admin, "dragonguard.admin.purge"));
        assertTrue(backend.hasPermission(admin, "dragonguard.bypass.cooldown"));
        // player.* is also implied since defaultOpLevel==4 grants '*'
        assertTrue(backend.hasPermission(admin, "dragonguard.player.list"));
    }

    @Test
    void explicitAdminRestoreHonoursWildcardHierarchy() {
        // op 4 → dragonguard.admin.* implied → check explicit node resolves true
        UUID admin = UUID.randomUUID();
        PermsBackend backend = new OpLevelPermsBackend(defaultCfg(), ops(Map.of(admin, 4)));
        assertTrue(backend.hasPermission(admin, "dragonguard.admin.restore"));
        assertTrue(backend.hasPermission(admin, "dragonguard.admin.restore.elsewhere"));
    }

    @Test
    void isLuckPermsActiveIsAlwaysFalse() {
        PermsBackend backend = new OpLevelPermsBackend(defaultCfg(), ops(Map.of()));
        assertFalse(backend.isLuckPermsActive());
    }

    @Test
    void opLevelLookupHonoursNullAsZero() {
        PermsBackend backend = new OpLevelPermsBackend(defaultCfg(), key -> null);
        assertEquals(0, backend.opLevel(UUID.randomUUID()));
    }

    @Test
    void nullAndEmptyNodesDeny() {
        UUID admin = UUID.randomUUID();
        PermsBackend backend = new OpLevelPermsBackend(defaultCfg(), ops(Map.of(admin, 4)));
        assertFalse(backend.hasPermission(admin, null));
        assertFalse(backend.hasPermission(admin, ""));
        assertFalse(backend.hasPermission(null, "dragonguard.admin.restore"));
    }
}
