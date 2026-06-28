package network.vonix.dragonguard.core.perms;

/**
 * Thrown when the LuckPerms reflection backend cannot bind because the
 * {@code net.luckperms.api.LuckPermsProvider} class is missing or the runtime
 * provider has not been registered yet. The factory catches this and falls back
 * to {@link OpLevelPermsBackend}.
 */
public class LuckPermsUnavailableException extends RuntimeException {

    public LuckPermsUnavailableException(String message) {
        super(message);
    }

    public LuckPermsUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
