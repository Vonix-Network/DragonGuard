/**
 * Permission resolution backends for DragonGuard core (subagent G).
 *
 * <p>This package owns the implementation of
 * {@link network.vonix.dragonguard.core.api.PermsBackend}:
 * <ul>
 *   <li>{@link network.vonix.dragonguard.core.perms.OpLevelPermsBackend} — vanilla op-level
 *       fallback. Maps op tiers to wildcard grants per {@link
 *       network.vonix.dragonguard.core.perms.PermsConfig}.</li>
 *   <li>{@link network.vonix.dragonguard.core.perms.LuckPermsPermsBackend} —
 *       reflection-only binding to LuckPerms; throws
 *       {@link network.vonix.dragonguard.core.perms.LuckPermsUnavailableException} if LP
 *       is not loaded.</li>
 *   <li>{@link network.vonix.dragonguard.core.perms.PermsBackendFactory} — selects between
 *       the two at runtime.</li>
 * </ul>
 *
 * <p>This package <b>never</b> imports {@code net.luckperms.*} at compile time and
 * <b>never</b> imports {@code net.minecraft.*}.
 */
package network.vonix.dragonguard.core.perms;
