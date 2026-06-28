package network.vonix.dragonguard.core.perms;

import network.vonix.dragonguard.core.api.PermsBackend;

import java.lang.reflect.Method;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.UUID;

/**
 * LuckPerms-backed permission resolver — <b>reflection only</b>.
 *
 * <p>The core JAR has zero compile-time dependency on {@code net.luckperms.*}. At
 * construction time we attempt {@code Class.forName("net.luckperms.api.LuckPermsProvider")};
 * any failure (class missing, provider not yet registered, IllegalStateException from
 * {@code LuckPermsProvider.get()}, etc.) is translated to
 * {@link LuckPermsUnavailableException} so the {@link PermsBackendFactory} can fall back
 * to {@link OpLevelPermsBackend}.
 *
 * <p>At query time we resolve a player's {@code PermissionData} via the standard LP API:
 * <pre>{@code
 *   LuckPerms lp = LuckPermsProvider.get();
 *   UserManager um = lp.getUserManager();
 *   User user = um.getUser(uuid);                 // primary group + user-specific overrides live here
 *   CachedDataManager cached = user.getCachedData();
 *   PermissionData pd = cached.getPermissionData();
 *   Tristate tri = pd.checkPermission(node);
 * }</pre>
 *
 * <p>If the user is not loaded into memory we conservatively return {@code false}.
 * The op-level lookup is still wired in so the API method {@link #opLevel(UUID)} works
 * regardless of LP availability.
 */
public final class LuckPermsPermsBackend implements PermsBackend {

    private static final String LP_PROVIDER_CLASS = "net.luckperms.api.LuckPermsProvider";

    private final Function<UUID,Integer> opLookup;

    // Cached reflective handles, resolved once in the constructor.
    private final Object luckPerms;                 // LuckPerms instance
    private final Object userManager;               // UserManager
    private final Method userManagerGetUser;        // UserManager#getUser(UUID)
    private final Method userGetCachedData;         // User#getCachedData()
    private final Method cachedGetPermissionData;   // CachedDataManager#getPermissionData()
    private final Method permissionDataCheck;       // PermissionData#checkPermission(String)
    private final Method tristateAsBoolean;         // Tristate#asBoolean()

    /**
     * Bind to the running LuckPerms provider.
     *
     * @throws LuckPermsUnavailableException if the LP API classes are missing or no
     *                                       provider is currently registered.
     */
    public LuckPermsPermsBackend(Function<UUID,Integer> opLookup) {
        this.opLookup = Objects.requireNonNull(opLookup, "opLookup");
        try {
            Class<?> providerClass = Class.forName(LP_PROVIDER_CLASS);
            Method getMethod = providerClass.getMethod("get");
            this.luckPerms = getMethod.invoke(null);
            if (this.luckPerms == null) {
                throw new LuckPermsUnavailableException("LuckPermsProvider.get() returned null");
            }

            Class<?> lpClass = this.luckPerms.getClass();
            Method getUserManagerM = findMethod(lpClass, "getUserManager");
            this.userManager = getUserManagerM.invoke(this.luckPerms);

            this.userManagerGetUser = findMethod(this.userManager.getClass(), "getUser", UUID.class);
            Class<?> userClass = Class.forName("net.luckperms.api.model.user.User");
            this.userGetCachedData = findMethod(userClass, "getCachedData");

            Class<?> cachedDataClass = Class.forName("net.luckperms.api.cacheddata.CachedDataManager");
            this.cachedGetPermissionData = findMethod(cachedDataClass, "getPermissionData");

            Class<?> permDataClass = Class.forName("net.luckperms.api.cacheddata.CachedPermissionData");
            this.permissionDataCheck = findMethod(permDataClass, "checkPermission", String.class);

            Class<?> tristateClass = Class.forName("net.luckperms.api.util.Tristate");
            this.tristateAsBoolean = findMethod(tristateClass, "asBoolean");
        } catch (LuckPermsUnavailableException e) {
            throw e;
        } catch (Throwable t) {
            throw new LuckPermsUnavailableException(
                    "LuckPerms reflective binding failed: " + t.getMessage(), t);
        }
    }

    private static Method findMethod(Class<?> owner, String name, Class<?>... args) throws NoSuchMethodException {
        // Walk the class + its interfaces in case the concrete impl declares the method on a parent.
        try {
            return owner.getMethod(name, args);
        } catch (NoSuchMethodException ignore) {
            for (Class<?> iface : owner.getInterfaces()) {
                try {
                    return iface.getMethod(name, args);
                } catch (NoSuchMethodException ignored) { /* keep walking */ }
            }
            throw new NoSuchMethodException(owner.getName() + "#" + name);
        }
    }

    @Override
    public boolean hasPermission(UUID playerUuid, String node) {
        if (playerUuid == null || node == null || node.isEmpty()) return false;
        try {
            Object user = userManagerGetUser.invoke(userManager, playerUuid);
            if (user == null) return false; // not loaded — conservative deny
            Object cached = userGetCachedData.invoke(user);
            if (cached == null) return false;
            Object permData = cachedGetPermissionData.invoke(cached);
            if (permData == null) return false;
            Object tristate = permissionDataCheck.invoke(permData, node);
            if (tristate == null) return false;
            Object result = tristateAsBoolean.invoke(tristate);
            return result instanceof Boolean b && b;
        } catch (Throwable t) {
            // LP runtime hiccup — fail closed, don't crash the caller.
            return false;
        }
    }

    @Override
    public int opLevel(UUID playerUuid) {
        if (playerUuid == null) return 0;
        Integer v = opLookup.apply(playerUuid);
        return v == null ? 0 : v;
    }

    @Override
    public boolean isLuckPermsActive() {
        return true;
    }
}
