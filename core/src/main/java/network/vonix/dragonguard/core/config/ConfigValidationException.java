package network.vonix.dragonguard.core.config;

/**
 * Thrown when a HOCON config value is missing, of the wrong type, or out of range.
 * Message ALWAYS includes the full dotted path of the offending value.
 */
public class ConfigValidationException extends RuntimeException {

    private final String path;

    public ConfigValidationException(String path, String reason) {
        super("Invalid config at '" + path + "': " + reason);
        this.path = path;
    }

    public ConfigValidationException(String path, String reason, Throwable cause) {
        super("Invalid config at '" + path + "': " + reason, cause);
        this.path = path;
    }

    public String path() { return path; }
}
