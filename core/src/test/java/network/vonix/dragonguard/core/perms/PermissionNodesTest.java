package network.vonix.dragonguard.core.perms;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PermissionNodesTest {

    @Test
    void bareStarImpliesAnything() {
        assertTrue(PermissionNodes.implies("*", "dragonguard.player.list"));
        assertTrue(PermissionNodes.implies("*", "anything.else"));
        assertTrue(PermissionNodes.implies("*", "*"));
    }

    @Test
    void wildcardHierarchyChain() {
        // '*' implies 'dragonguard.player.*' implies 'dragonguard.player.list'
        assertTrue(PermissionNodes.implies("*", "dragonguard.player.*"));
        assertTrue(PermissionNodes.implies("dragonguard.player.*", "dragonguard.player.list"));
        assertTrue(PermissionNodes.implies("dragonguard.*", "dragonguard.player.list"));
    }

    @Test
    void prefixOfWildcardIsAlsoImplied() {
        // 'dragonguard.admin.*' implies 'dragonguard.admin' itself.
        assertTrue(PermissionNodes.implies("dragonguard.admin.*", "dragonguard.admin"));
    }

    @Test
    void exactNodeOnlyImpliesItself() {
        assertTrue(PermissionNodes.implies("dragonguard.admin.restore", "dragonguard.admin.restore"));
        assertFalse(PermissionNodes.implies("dragonguard.admin.restore", "dragonguard.admin.purge"));
        assertFalse(PermissionNodes.implies("dragonguard.admin.restore", "dragonguard.admin.restore.elsewhere"));
    }

    @Test
    void unrelatedBranchesDoNotImply() {
        assertFalse(PermissionNodes.implies("dragonguard.player.*", "dragonguard.admin.restore"));
        assertFalse(PermissionNodes.implies("dragonguard.admin.*", "dragonguard.player.list"));
    }

    @Test
    void nullsDeny() {
        assertFalse(PermissionNodes.implies(null, "x"));
        assertFalse(PermissionNodes.implies("*", null));
        assertFalse(PermissionNodes.implies(null, null));
    }
}
