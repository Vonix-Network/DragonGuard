package network.vonix.dragonguard.core.perms;

/**
 * Utilities for permission-node hierarchy matching.
 *
 * <p>A node is dot-separated, e.g. {@code dragonguard.admin.restore}. A granted node ending in
 * {@code *} (preceded by {@code .} or the bare wildcard {@code *}) implies any node within
 * that subtree.
 *
 * <p>Examples:
 * <ul>
 *   <li>{@code *} implies everything</li>
 *   <li>{@code dragonguard.*} implies {@code dragonguard.admin.restore}</li>
 *   <li>{@code dragonguard.admin.*} implies {@code dragonguard.admin.restore}</li>
 *   <li>{@code dragonguard.admin.restore} implies only itself</li>
 * </ul>
 */
public final class PermissionNodes {

    private PermissionNodes() {}

    /**
     * True iff {@code granted} implies {@code target} under wildcard hierarchy rules.
     *
     * @param granted the node a player actually holds (possibly wildcarded)
     * @param target  the node being checked
     */
    public static boolean implies(String granted, String target) {
        if (granted == null || target == null) return false;
        if (granted.equals(target)) return true;
        if (granted.equals("*")) return true;
        if (granted.endsWith(".*")) {
            String prefix = granted.substring(0, granted.length() - 2);
            return target.equals(prefix) || target.startsWith(prefix + ".");
        }
        return false;
    }
}
