package network.vonix.dragonguard.core.perms;

import network.vonix.dragonguard.core.api.PermsBackend;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PermsBackendFactoryTest {

    @Test
    void factoryReturnsOpLevelWhenLuckPermsClassMissing() {
        // The test classpath has no net.luckperms.api.LuckPermsProvider on it,
        // so the factory MUST fall back to OpLevelPermsBackend even with preferLuckPerms=true.
        PermsConfig cfg = new PermsConfig(true, 4, 2, 4);
        PermsBackend backend = PermsBackendFactory.create(cfg, key -> 0);

        assertNotNull(backend);
        assertInstanceOf(OpLevelPermsBackend.class, backend);
        assertFalse(backend.isLuckPermsActive());
    }

    @Test
    void factoryRespectsPreferLuckPermsFalse() {
        PermsConfig cfg = new PermsConfig(false, 4, 2, 4);
        PermsBackend backend = PermsBackendFactory.create(cfg, key -> 0);
        assertInstanceOf(OpLevelPermsBackend.class, backend);
    }

    @Test
    void luckPermsBackendDirectInstantiationThrowsWhenLpMissing() {
        // Sanity: the LP backend itself throws LuckPermsUnavailableException when LP isn't on cp.
        assertThrows(LuckPermsUnavailableException.class,
                () -> new LuckPermsPermsBackend(key -> 0));
    }

    @Test
    void factoryRejectsNullArgs() {
        assertThrows(IllegalArgumentException.class,
                () -> PermsBackendFactory.create(null, key -> 0));
        assertThrows(IllegalArgumentException.class,
                () -> PermsBackendFactory.create(PermsConfig.defaults(), null));
    }

    @Test
    void backendFromFactoryWorksEndToEnd() {
        UUID admin = UUID.randomUUID();
        int hash = admin.hashCode();
        PermsBackend backend = PermsBackendFactory.create(
                PermsConfig.defaults(),
                key -> key == hash ? 4 : 0);
        // Explicit node honours wildcard hierarchy via OpLevel fallback.
        assertTrue(backend.hasPermission(admin, "dragonguard.admin.restore"));
    }
}
