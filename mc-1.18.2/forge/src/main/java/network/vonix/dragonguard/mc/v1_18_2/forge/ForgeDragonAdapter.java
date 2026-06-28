package network.vonix.dragonguard.mc.v1_18_2.forge;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import network.vonix.dragonguard.core.api.DragonAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Forge 1.18.2 implementation of {@link DragonAdapter}.
 *
 * <p>All operations are routed through the live {@link MinecraftServer}, so the
 * adapter is created on {@code ServerAboutToStartEvent} and discarded on
 * {@code ServerStoppingEvent} (the parent's {@link DragonGuardForge}).
 *
 * <p>Threading: callers are expected to be on the main server thread for
 * mutating ops (restore / setPersistenceRequired / teleport). Sweep reads can
 * race with chunk load/unload — we tolerate this by null-checking dimensions.
 */
public final class ForgeDragonAdapter implements DragonAdapter {

    private static final Logger LOG = LoggerFactory.getLogger("network.vonix.dragonguard.forge.adapter");

    private final MinecraftServer server;
    private final ForgeDragonClassDetector detector;

    public ForgeDragonAdapter(MinecraftServer server) {
        this(server, Set.of());
    }

    public ForgeDragonAdapter(MinecraftServer server, Set<String> allowlist) {
        this.server = Objects.requireNonNull(server, "server");
        this.detector = new ForgeDragonClassDetector(allowlist);
    }

    // ------------------------------------------------------------------ listing

    @Override
    public List<DragonSnapshot> listLoadedDragons() {
        List<DragonSnapshot> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity e : level.getAllEntities()) {
                if (!(e instanceof Mob mob)) continue;
                if (!detector.isDragon(mob)) continue;
                try {
                    out.add(snapshotOf(mob, level, now));
                } catch (Throwable t) {
                    LOG.warn("Failed to snapshot dragon {}: {}", e.getUUID(), t.toString());
                }
            }
        }
        return out;
    }

    @Override
    public Optional<DragonSnapshot> findLoaded(UUID entityUuid) {
        return snapshotNow(entityUuid);
    }

    @Override
    public Optional<DragonSnapshot> snapshotNow(UUID entityUuid) {
        Entity e = findEntity(entityUuid);
        if (!(e instanceof Mob mob)) return Optional.empty();
        ServerLevel level = (ServerLevel) e.level;
        try {
            return Optional.of(snapshotOf(mob, level, System.currentTimeMillis()));
        } catch (Throwable t) {
            LOG.warn("snapshotNow({}) failed: {}", entityUuid, t.toString());
            return Optional.empty();
        }
    }

    private DragonSnapshot snapshotOf(Mob mob, ServerLevel level, long now) {
        ResourceLocation typeKey = ForgeRegistries.ENTITIES.getKey(mob.getType());
        String typeStr = typeKey != null ? typeKey.toString() : "<unknown>";
        String name = "";
        try {
            name = mob.getName().getString();
        } catch (Throwable ignore) {}

        Optional<UUID> owner = Optional.empty();
        if (mob instanceof TamableAnimal tame) {
            UUID o = tame.getOwnerUUID();
            if (o != null) owner = Optional.of(o);
        }

        String dim = level.dimension().location().toString();
        Vec3 pos = mob.position();
        long cx = (long) Math.floor(pos.x) >> 4;
        long cz = (long) Math.floor(pos.z) >> 4;

        CompoundTag tag = new CompoundTag();
        try {
            mob.saveWithoutId(tag);
        } catch (Throwable t) {
            LOG.warn("saveWithoutId failed on {}: {}", mob.getUUID(), t.toString());
        }
        byte[] nbt = ForgeNbtCodec.encode(tag);

        return new DragonSnapshot(
                mob.getUUID(),
                typeStr,
                name,
                owner,
                owner.map(this::resolvePlayerName),
                dim,
                pos.x, pos.y, pos.z,
                cx, cz,
                mob.getHealth(),
                mob.getMaxHealth(),
                nbt,
                now
        );
    }

    // ------------------------------------------------------------------ restore

    @Override
    public Optional<UUID> restoreFromSnapshot(DragonSnapshot snapshot,
                                              String targetDimensionKey,
                                              double x, double y, double z) {
        ServerLevel level = levelOf(targetDimensionKey);
        if (level == null) {
            LOG.warn("restoreFromSnapshot: unknown dimension {}", targetDimensionKey);
            return Optional.empty();
        }
        ResourceLocation typeKey;
        try {
            typeKey = new ResourceLocation(snapshot.entityTypeKey());
        } catch (Exception e) {
            LOG.warn("restoreFromSnapshot: bad entity type key '{}'", snapshot.entityTypeKey());
            return Optional.empty();
        }
        EntityType<?> type = ForgeRegistries.ENTITIES.getValue(typeKey);
        if (type == null) {
            LOG.warn("restoreFromSnapshot: entity type {} not registered", typeKey);
            return Optional.empty();
        }
        Entity entity = type.create(level);
        if (entity == null) {
            LOG.warn("restoreFromSnapshot: type.create returned null for {}", typeKey);
            return Optional.empty();
        }
        try {
            CompoundTag tag = ForgeNbtCodec.decode(snapshot.nbtBlob());
            // Strip any persistent UUID — entity.load will rebuild, then we set it.
            entity.load(tag);
        } catch (Throwable t) {
            LOG.warn("restoreFromSnapshot: load NBT failed for {}: {}", typeKey, t.toString());
            // continue with default state
        }
        UUID desired = snapshot.entityUuid();
        if (desired != null) {
            entity.setUUID(desired);
        }
        entity.moveTo(x, y, z, entity.getYRot(), entity.getXRot());

        if (!level.addFreshEntity(entity)) {
            LOG.warn("restoreFromSnapshot: addFreshEntity rejected {} at {}/{}/{}/{}", typeKey, targetDimensionKey, x, y, z);
            return Optional.empty();
        }
        return Optional.of(entity.getUUID());
    }

    // ------------------------------------------------------------------ persistence flag

    @Override
    public boolean setPersistenceRequired(UUID entityUuid, boolean required) {
        Entity e = findEntity(entityUuid);
        if (!(e instanceof Mob mob)) return false;
        // 1.18.2 Mob exposes only setPersistenceRequired() (no-arg, sets to true).
        // To "unset", we'd need to mutate the persistenceRequired field via AT — out
        // of scope. We silently no-op for required=false and return true if the
        // current state already matches.
        if (required) {
            mob.setPersistenceRequired();
            return true;
        }
        // best-effort: report whether it's already non-persistent
        return !mob.isPersistenceRequired();
    }

    // ------------------------------------------------------------------ player name

    @Override
    public String resolvePlayerName(UUID playerUuid) {
        if (playerUuid == null) return "<unknown>";
        ServerPlayer online = server.getPlayerList().getPlayer(playerUuid);
        if (online != null) return online.getGameProfile().getName();
        try {
            GameProfile profile = server.getProfileCache().get(playerUuid).orElse(null);
            if (profile != null && profile.getName() != null) return profile.getName();
        } catch (Throwable ignore) {}
        return "<unknown>";
    }

    // ------------------------------------------------------------------ teleport

    @Override
    public boolean teleportTo(UUID entityUuid, UUID targetPlayerUuid) {
        Entity e = findEntity(entityUuid);
        if (e == null) return false;
        ServerPlayer target = server.getPlayerList().getPlayer(targetPlayerUuid);
        if (target == null) return false;
        ServerLevel destLevel = target.getLevel();
        Vec3 p = target.position();
        return teleportEntity(e, destLevel, p.x, p.y, p.z, target.getYRot(), target.getXRot());
    }

    @Override
    public boolean teleportToCoords(UUID entityUuid, String dimensionKey,
                                    double x, double y, double z) {
        Entity e = findEntity(entityUuid);
        if (e == null) return false;
        ServerLevel destLevel = levelOf(dimensionKey);
        if (destLevel == null) return false;
        return teleportEntity(e, destLevel, x, y, z, e.getYRot(), e.getXRot());
    }

    private boolean teleportEntity(Entity e, ServerLevel destLevel,
                                   double x, double y, double z,
                                   float yaw, float pitch) {
        try {
            if (e.level != destLevel) {
                // 1.18.2: Entity#teleportTo(ServerLevel, double, double, double,
                //   java.util.Set<net.minecraft.world.entity.player.Player.???>, float, float)
                // exists with RelativeMovement set. Simpler and reliable: changeDimension.
                Entity moved = e.changeDimension(destLevel, new SimpleTeleporter(x, y, z, yaw, pitch));
                return moved != null;
            }
            e.moveTo(x, y, z, yaw, pitch);
            return true;
        } catch (Throwable t) {
            LOG.warn("teleport failed for {}: {}", e.getUUID(), t.toString());
            return false;
        }
    }

    /**
     * Minimal {@link net.minecraftforge.common.util.ITeleporter} replacement that
     * just places the entity at fixed coords.
     */
    private static final class SimpleTeleporter implements net.minecraftforge.common.util.ITeleporter {
        private final double x, y, z;
        private final float yaw, pitch;
        SimpleTeleporter(double x, double y, double z, float yaw, float pitch) {
            this.x = x; this.y = y; this.z = z; this.yaw = yaw; this.pitch = pitch;
        }
        @Override
        public Entity placeEntity(Entity entity, ServerLevel currentWorld, ServerLevel destWorld,
                                  float yawArg, java.util.function.Function<Boolean, Entity> repositionEntity) {
            Entity placed = repositionEntity.apply(false);
            if (placed != null) placed.moveTo(x, y, z, yaw, pitch);
            return placed;
        }
    }

    // ------------------------------------------------------------------ misc

    @Override
    public boolean isDragonEntityType(String entityTypeKey) {
        return detector.isDragonEntityType(entityTypeKey);
    }

    @Override
    public Path worldDir() {
        // overworld save dir == server world dir for our purposes
        return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
    }

    // ------------------------------------------------------------------ helpers

    /** Search every dimension for an entity by UUID. */
    private Entity findEntity(UUID id) {
        if (id == null) return null;
        for (ServerLevel level : server.getAllLevels()) {
            Entity e = level.getEntity(id);
            if (e != null) return e;
        }
        return null;
    }

    private ServerLevel levelOf(String dimKey) {
        if (dimKey == null) return null;
        try {
            ResourceLocation rl = new ResourceLocation(dimKey);
            ResourceKey<Level> key = ResourceKey.create(Registry.DIMENSION_REGISTRY, rl);
            return server.getLevel(key);
        } catch (Exception e) {
            return null;
        }
    }

    /** Exposed for ForgeEntityHooks. */
    ForgeDragonClassDetector detector() {
        return detector;
    }

    MinecraftServer server() {
        return server;
    }
}
