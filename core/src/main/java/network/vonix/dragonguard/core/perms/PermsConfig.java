package network.vonix.dragonguard.core.perms;

/**
 * Minimal view of the configuration the perms module needs. The config module
 * (subagent H) constructs an instance; perms never depends on the concrete config class.
 *
 * @param preferLuckPerms     when true, the factory tries the LuckPerms reflection backend
 *                            first and silently falls back to op-level if LP is absent.
 * @param defaultOpLevel      the minimum vanilla op level that grants any
 *                            {@code dragonguard.*} node under the op-level backend
 *                            (commonly 4; lower values are permissive).
 * @param playerOpLevel       the minimum op level that grants {@code dragonguard.player.*}
 *                            nodes under the op-level backend (commonly 2).
 * @param adminOpLevel        the minimum op level that grants {@code dragonguard.admin.*}
 *                            and {@code dragonguard.bypass.*} nodes (commonly 4).
 */
public record PermsConfig(
        boolean preferLuckPerms,
        int defaultOpLevel,
        int playerOpLevel,
        int adminOpLevel) {

    /** Sensible defaults matching vanilla op tiers. */
    public static PermsConfig defaults() {
        return new PermsConfig(true, 4, 2, 4);
    }
}
