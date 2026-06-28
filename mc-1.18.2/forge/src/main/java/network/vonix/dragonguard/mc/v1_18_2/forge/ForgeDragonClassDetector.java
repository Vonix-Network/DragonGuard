package network.vonix.dragonguard.mc.v1_18_2.forge;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Best-effort recognizer for "dragon" entities at runtime.
 *
 * <p>Detection sources, OR'd together:
 * <ol>
 *   <li>Configured allowlist of entity-type registry keys
 *       (e.g. {@code isleofberk:night_fury}).</li>
 *   <li>Class-hierarchy match against well-known dragon base classes loaded
 *       from optional mods. Reflection only: {@link Class#forName(String)}
 *       failures are swallowed.</li>
 *   <li>Heuristic substring match on the registry key
 *       (contains {@code "dragon"} or {@code "drake"} or {@code "wyvern"}).</li>
 * </ol>
 *
 * <p>The reflection targets currently scanned are:
 * <ul>
 *   <li>{@code com.GACMD.isleofberk.entity.base.dragon.ADragonBase}
 *       (Isle of Berk)</li>
 *   <li>{@code net.redgitreds.inferno.entity.AbstractDragon}
 *       (Inferno — best-guess; falls back silently if absent)</li>
 *   <li>{@code net.redgitreds.inferno.entity.AbstractInfernoMob}
 *       (Inferno — secondary)</li>
 *   <li>{@code net.minecraft.world.entity.boss.enderdragon.EnderDragon}
 *       (vanilla, always present)</li>
 * </ul>
 */
public final class ForgeDragonClassDetector {

    private static final String[] DRAGON_CLASS_NAMES = {
        "com.GACMD.isleofberk.entity.base.dragon.ADragonBase",
        "net.redgitreds.inferno.entity.AbstractDragon",
        "net.redgitreds.inferno.entity.AbstractInfernoMob",
        "net.minecraft.world.entity.boss.enderdragon.EnderDragon"
    };

    /** Resolved Class<?> tokens for whichever dragon bases were on the classpath. */
    private static final Class<?>[] LOADED_BASES = resolveBases();

    /** Cache of entity-type-key -> dragon? so we don't hammer reflection on each tick. */
    private final ConcurrentHashMap<String, Boolean> typeKeyCache = new ConcurrentHashMap<>();

    private final Set<String> allowlist;

    public ForgeDragonClassDetector(Set<String> allowlist) {
        this.allowlist = allowlist == null ? Set.of() : Set.copyOf(allowlist);
    }

    /** Type-key-only check (no live entity). Used by core's allowlist-aware paths. */
    public boolean isDragonEntityType(String entityTypeKey) {
        if (entityTypeKey == null || entityTypeKey.isEmpty()) return false;
        Boolean cached = typeKeyCache.get(entityTypeKey);
        if (cached != null) return cached;

        boolean hit = computeTypeKeyHit(entityTypeKey);
        typeKeyCache.put(entityTypeKey, hit);
        return hit;
    }

    private boolean computeTypeKeyHit(String key) {
        if (allowlist.contains(key)) return true;
        String lower = key.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("dragon") || lower.contains("drake") || lower.contains("wyvern")) {
            return true;
        }
        // Resolve EntityType -> entity class via Forge registry and test class hierarchy.
        try {
            ResourceLocation rl = new ResourceLocation(key);
            var type = ForgeRegistries.ENTITIES.getValue(rl);
            if (type != null) {
                // EntityType doesn't expose its class publicly in a clean way; we
                // can't reliably classify by type alone, so fall through to live-check.
                return false;
            }
        } catch (Exception ignore) {
            // bad resource location => not a dragon
        }
        return false;
    }

    /** Live check: looks at both type key and entity class hierarchy. */
    public boolean isDragon(Entity entity) {
        if (entity == null) return false;
        try {
            ResourceLocation rl = ForgeRegistries.ENTITIES.getKey(entity.getType());
            if (rl != null && isDragonEntityType(rl.toString())) return true;
        } catch (Throwable ignore) {}
        // class-hierarchy match
        for (Class<?> base : LOADED_BASES) {
            if (base != null && base.isInstance(entity)) return true;
        }
        return false;
    }

    private static Class<?>[] resolveBases() {
        Class<?>[] out = new Class<?>[DRAGON_CLASS_NAMES.length];
        for (int i = 0; i < DRAGON_CLASS_NAMES.length; i++) {
            out[i] = tryLoad(DRAGON_CLASS_NAMES[i]);
        }
        return out;
    }

    private static Class<?> tryLoad(String fqcn) {
        try {
            return Class.forName(fqcn, false, ForgeDragonClassDetector.class.getClassLoader());
        } catch (Throwable t) {
            return null;
        }
    }
}
