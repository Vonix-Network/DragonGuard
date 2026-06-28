package network.vonix.dragonguard.core.attribution;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * Universal owner-resolution chain. Pure Java — no Minecraft imports.
 *
 * <p>Walks the 6-step chain from the {@code minecraft-mod-development} skill:
 * <ol>
 *     <li>Player rider / controlling passenger</li>
 *     <li>{@code TamableAnimal.getOwnerUUID()}</li>
 *     <li>{@code OwnableEntity.getOwnerUUID()} (1.20.2+)</li>
 *     <li>Projectile owner — recurses into that entity's chain</li>
 *     <li>Recent damager (within the damage-history window)</li>
 *     <li>Well-known NBT owner keys (Create deployerUUID, Mekanism ownerUUID, ...)</li>
 * </ol>
 * Falling off the end yields {@link AttributionResult.NaturalSpawn} (or
 * {@link AttributionResult.NaturalRaid} when the loader flags it via a sentinel
 * NBT key — see {@link #RAID_NBT_KEY}).
 *
 * <p>Recursion is bounded by {@link #DEFAULT_MAX_DEPTH}; loader supplies a
 * lookup function for the projectile chain.
 */
public final class AttributionResolver {

    public static final int DEFAULT_MAX_DEPTH = 4;

    /**
     * If a loader sets this NBT key (any non-null UUID value) in
     * {@link AttributionInput#nbtOwnerCandidates()}, the entity is considered
     * part of an active raid and {@link AttributionResult.NaturalRaid} is
     * returned when no player attribution is found.
     */
    public static final String RAID_NBT_KEY = "__raid__";

    private final int maxDepth;
    private final Function<UUID, Optional<AttributionInput>> lookup;

    /**
     * @param lookup function the loader supplies that maps an entity uuid to its
     *               {@link AttributionInput}. Used to recurse on projectile owners
     *               (which are themselves entities, e.g. an arrow shot by a skeleton
     *               ridden by a player). May return empty when the owner entity is
     *               not loaded — in that case the projectile owner uuid is treated
     *               as the actor directly.
     */
    public AttributionResolver(Function<UUID, Optional<AttributionInput>> lookup) {
        this(lookup, DEFAULT_MAX_DEPTH);
    }

    public AttributionResolver(Function<UUID, Optional<AttributionInput>> lookup, int maxDepth) {
        this.lookup = lookup == null ? (u -> Optional.empty()) : lookup;
        if (maxDepth < 1) throw new IllegalArgumentException("maxDepth must be >= 1");
        this.maxDepth = maxDepth;
    }

    /** Convenience resolver with no projectile lookup (single-hop only). */
    public static AttributionResolver standalone() {
        return new AttributionResolver(u -> Optional.empty());
    }

    public int maxDepth() { return maxDepth; }

    /** Resolve a single attribution input. Never returns null. */
    public AttributionResult resolve(AttributionInput input) {
        if (input == null) throw new NullPointerException("input");
        return resolveInternal(input, 0);
    }

    private AttributionResult resolveInternal(AttributionInput in, int depth) {
        final String sentinel = AttributionResult.sentinelFor(in.entityTypeKey());

        if (depth >= maxDepth) {
            return new AttributionResult.Unknown(sentinel, depth);
        }

        // 1. Rider (player passenger)
        if (in.ridingPlayerUuid().isPresent()) {
            return new AttributionResult.Rider(in.ridingPlayerUuid().get(), sentinel, depth);
        }

        // 2. TamableAnimal owner
        if (in.ownerUuidFromTamable().isPresent()) {
            return new AttributionResult.Owner(in.ownerUuidFromTamable().get(), sentinel, depth);
        }

        // 2b. OwnableEntity owner
        if (in.ownableEntityOwnerUuid().isPresent()) {
            return new AttributionResult.Owner(in.ownableEntityOwnerUuid().get(), sentinel, depth);
        }

        // 3. Projectile chain — recurse on the shooter
        if (in.projectileOwnerUuid().isPresent()) {
            UUID shooter = in.projectileOwnerUuid().get();
            Optional<AttributionInput> next = lookup.apply(shooter);
            if (next.isPresent()) {
                AttributionResult chain = resolveInternal(next.get(), depth + 1);
                if (chain.hasPlayerActor()) {
                    return new AttributionResult.Projectile(chain.actorUuid(), sentinel, depth + 1);
                }
                // chain bottomed out without a player — fall through to steps 4-6
            } else {
                // No lookup for the shooter — assume the uuid is already a player.
                return new AttributionResult.Projectile(shooter, sentinel, depth + 1);
            }
        }

        // 4. Recent damager
        if (in.recentDamagerUuid().isPresent()) {
            return new AttributionResult.Indirect(in.recentDamagerUuid().get(), sentinel, depth);
        }

        // 5. NBT keys (well-known first, then any others)
        if (!in.nbtOwnerCandidates().isEmpty()) {
            for (String key : AttributionInput.WELL_KNOWN_NBT_KEYS) {
                UUID u = in.nbtOwnerCandidates().get(key);
                if (u != null) {
                    return new AttributionResult.Tamer(u, sentinel, depth + 1);
                }
            }
            // fall back to any remaining entry that isn't the raid sentinel
            for (var e : in.nbtOwnerCandidates().entrySet()) {
                if (RAID_NBT_KEY.equals(e.getKey())) continue;
                if (e.getValue() != null) {
                    return new AttributionResult.Tamer(e.getValue(), sentinel, depth + 1);
                }
            }
        }

        // 6. Natural — raid sentinel?
        if (in.nbtOwnerCandidates().containsKey(RAID_NBT_KEY)) {
            return new AttributionResult.NaturalRaid(sentinel, depth);
        }
        return new AttributionResult.NaturalSpawn(sentinel, depth);
    }
}
