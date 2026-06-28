package network.vonix.dragonguard.mc.v1_18_2.forge;

import com.mojang.authlib.GameProfile;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;
import java.util.UUID;

/**
 * Name &lt;-&gt; UUID resolution for DragonGuard command arguments.
 * Online players are resolved through {@link MinecraftServer#getPlayerList()};
 * offline players go through the server's GameProfile cache.
 */
public final class ForgePlayerResolver {

    private final MinecraftServer server;

    public ForgePlayerResolver(MinecraftServer server) {
        this.server = server;
    }

    /** Resolve a player name to a UUID (online or cached offline). */
    public Optional<UUID> uuidOf(String name) {
        if (name == null || name.isBlank()) return Optional.empty();
        ServerPlayer online = server.getPlayerList().getPlayerByName(name);
        if (online != null) return Optional.of(online.getUUID());
        try {
            return server.getProfileCache().get(name).map(GameProfile::getId);
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /** Resolve a UUID to a display name (online or cached offline). */
    public Optional<String> nameOf(UUID uuid) {
        if (uuid == null) return Optional.empty();
        ServerPlayer online = server.getPlayerList().getPlayer(uuid);
        if (online != null) return Optional.of(online.getGameProfile().getName());
        try {
            return server.getProfileCache().get(uuid).map(GameProfile::getName);
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /**
     * Accept either a UUID string or a player name and return a UUID.
     * Used for ArgType.NAME_OR_UUID where the value is a player reference.
     * Note: NAME_OR_UUID is also used for DRAGON identifiers — those are
     * forwarded verbatim and the handler resolves them against the ledger.
     */
    public Optional<UUID> parsePlayerRef(String raw) {
        if (raw == null || raw.isBlank()) return Optional.empty();
        try {
            return Optional.of(UUID.fromString(raw));
        } catch (IllegalArgumentException ignored) {
            return uuidOf(raw);
        }
    }
}
