package network.vonix.dragonguard.core.config;

import java.util.List;
import java.util.function.Function;

/**
 * Typed, addressable view of every leaf value in {@link DragonGuardConfig}.
 *
 * <p>Used by {@code /dragonadmin config get|set} so the command layer can
 * round-trip values through HOCON without reflection. Each entry knows:
 * <ul>
 *   <li>its dotted HOCON path (without the {@code dragonguard.} prefix),</li>
 *   <li>its Java type,</li>
 *   <li>how to read it from a {@link DragonGuardConfig},</li>
 *   <li>how to parse a string back into the typed value.</li>
 * </ul>
 */
public enum ConfigKey {

    DATABASE_FILE                  ("database.file",                  String.class,  c -> c.database().file(),                       ConfigKey::asString),
    DATABASE_BACKUP_INTERVAL_HOURS ("database.backup-interval-hours", Integer.class, c -> c.database().backupIntervalHours(),        ConfigKey::asInt),
    DATABASE_BACKUP_RETAIN_DAYS    ("database.backup-retain-days",    Integer.class, c -> c.database().backupRetainDays(),           ConfigKey::asInt),
    DATABASE_BACKUP_DIR            ("database.backup-dir",            String.class,  c -> c.database().backupDir(),                  ConfigKey::asString),

    PERSISTENCE_AUTO_PROTECT_TAMED ("persistence.auto-protect-tamed", Boolean.class, c -> c.persistence().autoProtectTamed(),        ConfigKey::asBool),
    PERSISTENCE_ENFORCE_ON_LOAD    ("persistence.enforce-on-load",    Boolean.class, c -> c.persistence().enforceOnLoad(),           ConfigKey::asBool),
    PERSISTENCE_SWEEP_INTERVAL_SEC ("persistence.sweep-interval-seconds", Integer.class, c -> c.persistence().sweepIntervalSeconds(), ConfigKey::asInt),

    COOLDOWNS_RECALL_SECONDS       ("cooldowns.recall-seconds",       Integer.class, c -> c.cooldowns().recallSeconds(),             ConfigKey::asInt),
    COOLDOWNS_RECALL_CROSS_DIM     ("cooldowns.recall-cross-dim",     Boolean.class, c -> c.cooldowns().recallCrossDim(),            ConfigKey::asBool),
    COOLDOWNS_TRANSFER_TTL_SECONDS ("cooldowns.transfer-ttl-seconds", Integer.class, c -> c.cooldowns().transferTtlSeconds(),        ConfigKey::asInt),

    RESTORE_MAX_SNAPSHOT_AGE_DAYS  ("restore.max-snapshot-age-days",  Integer.class, c -> c.restore().maxSnapshotAgeDays(),          ConfigKey::asInt),
    RESTORE_WARN_STALE             ("restore.warn-stale",             Boolean.class, c -> c.restore().warnStale(),                   ConfigKey::asBool),

    METRICS_BSTATS_ENABLED         ("metrics.bstats-enabled",         Boolean.class, c -> c.metrics().bstatsEnabled(),               ConfigKey::asBool),

    BRAND_TAG                      ("brand.tag",                      String.class,  c -> c.brand().tag(),                           ConfigKey::asString),
    BRAND_COLOR                    ("brand.color",                    String.class,  c -> c.brand().color(),                         ConfigKey::asString),

    PERMISSIONS_FORCE_LUCKPERMS    ("permissions.force-luckperms",    Boolean.class, c -> c.permissions().forceLuckperms(),          ConfigKey::asBool),
    PERMISSIONS_DEFAULT_OP_LEVEL   ("permissions.default-op-level",   Integer.class, c -> c.permissions().defaultOpLevel(),          ConfigKey::asInt),

    SPECIES_ALLOWLIST              ("species-allowlist",              List.class,    DragonGuardConfig::speciesAllowlist,            ConfigKey::asStringList);

    private final String path;
    private final Class<?> type;
    private final Function<DragonGuardConfig, Object> getter;
    private final Function<String, Object> parser;

    <T> ConfigKey(String path, Class<T> type,
                  Function<DragonGuardConfig, ?> getter,
                  Function<String, ?> parser) {
        this.path = path;
        this.type = type;
        @SuppressWarnings("unchecked")
        Function<DragonGuardConfig, Object> g = (Function<DragonGuardConfig, Object>) getter;
        @SuppressWarnings("unchecked")
        Function<String, Object> p = (Function<String, Object>) parser;
        this.getter = g;
        this.parser = p;
    }

    public String path()       { return path; }
    public String fullPath()   { return "dragonguard." + path; }
    public Class<?> type()     { return type; }

    public Object get(DragonGuardConfig cfg) { return getter.apply(cfg); }

    /** Parse a raw user-supplied string into the key's typed value. Throws on bad input. */
    public Object parse(String raw) {
        try {
            return parser.apply(raw);
        } catch (RuntimeException ex) {
            throw new ConfigValidationException(fullPath(),
                    "cannot parse '" + raw + "' as " + type.getSimpleName(), ex);
        }
    }

    public static ConfigKey ofPath(String path) {
        String p = path.startsWith("dragonguard.") ? path.substring("dragonguard.".length()) : path;
        for (ConfigKey k : values()) if (k.path.equals(p)) return k;
        throw new ConfigValidationException("dragonguard." + p, "unknown config key");
    }

    // --- parsers ---
    private static Object asString(String s)  { return s; }
    private static Object asInt(String s)     { return Integer.parseInt(s.trim()); }
    private static Object asBool(String s) {
        String t = s.trim().toLowerCase();
        if (t.equals("true") || t.equals("yes") || t.equals("on"))  return Boolean.TRUE;
        if (t.equals("false") || t.equals("no") || t.equals("off")) return Boolean.FALSE;
        throw new IllegalArgumentException("not a boolean: " + s);
    }
    private static Object asStringList(String s) {
        String t = s.trim();
        if (t.isEmpty() || t.equals("[]")) return List.of();
        if (t.startsWith("[") && t.endsWith("]")) t = t.substring(1, t.length() - 1);
        String[] parts = t.split(",");
        java.util.List<String> out = new java.util.ArrayList<>(parts.length);
        for (String part : parts) {
            String trimmed = part.trim().replaceAll("^\"|\"$", "");
            if (!trimmed.isEmpty()) out.add(trimmed);
        }
        return List.copyOf(out);
    }
}
