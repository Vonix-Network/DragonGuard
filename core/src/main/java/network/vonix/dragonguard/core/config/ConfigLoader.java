package network.vonix.dragonguard.core.config;

import com.typesafe.config.Config;
import com.typesafe.config.ConfigException;
import com.typesafe.config.ConfigFactory;
import com.typesafe.config.ConfigParseOptions;
import com.typesafe.config.ConfigRenderOptions;
import com.typesafe.config.ConfigSyntax;
import com.typesafe.config.ConfigValue;
import com.typesafe.config.ConfigValueFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Reads / writes {@code <serverDir>/config/dragonguard.conf} as HOCON.
 *
 * <p>If the file is missing on {@link #load(Path)} the baked-in default
 * (see {@link #DEFAULT_CONFIG}) is written and parsed. Partial overrides
 * are merged onto defaults via Typesafe Config's {@code withFallback}, so
 * a user can specify only the keys they care about.</p>
 */
public final class ConfigLoader {

    public static final String CONFIG_SUBDIR  = "config";
    public static final String CONFIG_FILE    = "dragonguard.conf";
    public static final String ROOT_NAMESPACE = "dragonguard";

    /** Baked-in default config — quoted verbatim from SHARED-CONTRACTS.md §6. */
    public static final String DEFAULT_CONFIG = """
            dragonguard {
              database {
                file = "dragonguard.db"
                backup-interval-hours = 24
                backup-retain-days = 14
                backup-dir = "dragonguard-backups"
              }
              persistence {
                auto-protect-tamed = true     # set PersistenceRequired=true on every newly-tamed dragon
                enforce-on-load = true        # re-apply on chunk load
                sweep-interval-seconds = 300  # tracker scan period
              }
              cooldowns {
                recall-seconds = 300
                recall-cross-dim = true
                transfer-ttl-seconds = 60
              }
              restore {
                max-snapshot-age-days = 7
                warn-stale = true
              }
              metrics { bstats-enabled = true }
              brand { tag = "[DragonGuard]", color = "gold" }
              permissions { force-luckperms = false, default-op-level = 2 }
              species-allowlist = []  # if non-empty, ONLY these entity-type keys count as dragons
            }
            """;

    private ConfigLoader() {}

    /** Resolves the canonical config file path under the server directory. */
    public static Path configFile(Path serverDir) {
        return serverDir.resolve(CONFIG_SUBDIR).resolve(CONFIG_FILE);
    }

    /**
     * Load (and create if missing) the dragonguard config from {@code serverDir/config/dragonguard.conf}.
     * Partial user overrides are merged on top of the baked-in defaults.
     */
    public static DragonGuardConfig load(Path serverDir) {
        Path file = configFile(serverDir);
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                Files.writeString(file, DEFAULT_CONFIG);
            }
        } catch (IOException ex) {
            throw new ConfigValidationException(serverDir.toString(), "IO error: " + ex.getMessage(), ex);
        }
        Config defaults = ConfigFactory.parseString(DEFAULT_CONFIG);
        Config user;
        try {
            user = ConfigFactory.parseFile(file.toFile(),
                    ConfigParseOptions.defaults().setSyntax(ConfigSyntax.CONF));
        } catch (ConfigException ex) {
            throw new ConfigValidationException(file.toString(), "HOCON parse error: " + ex.getMessage(), ex);
        }
        Config merged;
        try {
            merged = user.withFallback(defaults).resolve();
        } catch (ConfigException ex) {
            throw new ConfigValidationException(file.toString(), "HOCON parse error: " + ex.getMessage(), ex);
        }
        return fromConfig(merged);
    }

    /** Parse a raw HOCON string (already containing the {@code dragonguard {…}} block). */
    public static DragonGuardConfig parse(String hocon) {
        Config defaults = ConfigFactory.parseString(DEFAULT_CONFIG);
        Config user;
        try {
            user = ConfigFactory.parseString(hocon);
        } catch (ConfigException ex) {
            throw new ConfigValidationException("<string>", "HOCON parse error: " + ex.getMessage(), ex);
        }
        return fromConfig(user.withFallback(defaults).resolve());
    }

    private static DragonGuardConfig fromConfig(Config root) {
        Config c = req(root, ROOT_NAMESPACE);

        Config db = req(c, "database");
        var database = new DragonGuardConfig.Database(
                reqString(db, "database.file"),
                reqNonNegInt(db, "database.backup-interval-hours"),
                reqNonNegInt(db, "database.backup-retain-days"),
                reqString(db, "database.backup-dir")
        );
        if (database.file().isBlank())
            throw new ConfigValidationException("dragonguard.database.file", "must not be blank");
        if (database.backupDir().isBlank())
            throw new ConfigValidationException("dragonguard.database.backup-dir", "must not be blank");

        Config pe = req(c, "persistence");
        var persistence = new DragonGuardConfig.Persistence(
                reqBool(pe, "persistence.auto-protect-tamed"),
                reqBool(pe, "persistence.enforce-on-load"),
                reqPosInt(pe, "persistence.sweep-interval-seconds")
        );

        Config co = req(c, "cooldowns");
        var cooldowns = new DragonGuardConfig.Cooldowns(
                reqNonNegInt(co, "cooldowns.recall-seconds"),
                reqBool(co, "cooldowns.recall-cross-dim"),
                reqPosInt(co, "cooldowns.transfer-ttl-seconds")
        );

        Config re = req(c, "restore");
        var restore = new DragonGuardConfig.Restore(
                reqPosInt(re, "restore.max-snapshot-age-days"),
                reqBool(re, "restore.warn-stale")
        );

        Config me = req(c, "metrics");
        var metrics = new DragonGuardConfig.Metrics(reqBool(me, "metrics.bstats-enabled"));

        Config br = req(c, "brand");
        var brand = new DragonGuardConfig.Brand(
                reqString(br, "brand.tag"),
                reqString(br, "brand.color")
        );

        Config pm = req(c, "permissions");
        int opLevel = reqNonNegInt(pm, "permissions.default-op-level");
        if (opLevel > 4)
            throw new ConfigValidationException("dragonguard.permissions.default-op-level",
                    "must be in [0,4], was " + opLevel);
        var permissions = new DragonGuardConfig.Permissions(
                reqBool(pm, "permissions.force-luckperms"),
                opLevel
        );

        List<String> species;
        try {
            species = c.getStringList("species-allowlist");
        } catch (ConfigException ex) {
            throw new ConfigValidationException("dragonguard.species-allowlist",
                    "must be a list of strings", ex);
        }

        return new DragonGuardConfig(database, persistence, cooldowns, restore,
                metrics, brand, permissions, species);
    }

    // -- accessors that throw ConfigValidationException with full path --

    private static Config req(Config c, String key) {
        try { return c.getConfig(key); }
        catch (ConfigException ex) {
            throw new ConfigValidationException(qualify(c, key), "missing or not an object", ex);
        }
    }

    private static String reqString(Config c, String fullPath) {
        String leaf = leaf(fullPath);
        try { return c.getString(leaf); }
        catch (ConfigException ex) {
            throw new ConfigValidationException("dragonguard." + fullPath, "must be a string", ex);
        }
    }

    private static boolean reqBool(Config c, String fullPath) {
        String leaf = leaf(fullPath);
        try { return c.getBoolean(leaf); }
        catch (ConfigException ex) {
            throw new ConfigValidationException("dragonguard." + fullPath, "must be a boolean", ex);
        }
    }

    private static int reqNonNegInt(Config c, String fullPath) {
        int v = reqInt(c, fullPath);
        if (v < 0)
            throw new ConfigValidationException("dragonguard." + fullPath, "must be >= 0, was " + v);
        return v;
    }

    private static int reqPosInt(Config c, String fullPath) {
        int v = reqInt(c, fullPath);
        if (v <= 0)
            throw new ConfigValidationException("dragonguard." + fullPath, "must be > 0, was " + v);
        return v;
    }

    private static int reqInt(Config c, String fullPath) {
        String leaf = leaf(fullPath);
        try { return c.getInt(leaf); }
        catch (ConfigException ex) {
            throw new ConfigValidationException("dragonguard." + fullPath, "must be an integer", ex);
        }
    }

    private static String leaf(String fullPath) {
        int i = fullPath.indexOf('.');
        return i < 0 ? fullPath : fullPath.substring(i + 1);
    }

    private static String qualify(Config c, String key) {
        try {
            return c.origin().description() != null
                    ? "dragonguard." + key
                    : key;
        } catch (Exception e) { return key; }
    }

    /**
     * Render the given config back to a HOCON string. Used by /dragonadmin config set
     * to persist the edited config.
     */
    public static String render(DragonGuardConfig cfg) {
        Config c = ConfigFactory.empty()
                .withValue("dragonguard.database.file",                  v(cfg.database().file()))
                .withValue("dragonguard.database.backup-interval-hours", v(cfg.database().backupIntervalHours()))
                .withValue("dragonguard.database.backup-retain-days",    v(cfg.database().backupRetainDays()))
                .withValue("dragonguard.database.backup-dir",            v(cfg.database().backupDir()))
                .withValue("dragonguard.persistence.auto-protect-tamed", v(cfg.persistence().autoProtectTamed()))
                .withValue("dragonguard.persistence.enforce-on-load",    v(cfg.persistence().enforceOnLoad()))
                .withValue("dragonguard.persistence.sweep-interval-seconds", v(cfg.persistence().sweepIntervalSeconds()))
                .withValue("dragonguard.cooldowns.recall-seconds",       v(cfg.cooldowns().recallSeconds()))
                .withValue("dragonguard.cooldowns.recall-cross-dim",     v(cfg.cooldowns().recallCrossDim()))
                .withValue("dragonguard.cooldowns.transfer-ttl-seconds", v(cfg.cooldowns().transferTtlSeconds()))
                .withValue("dragonguard.restore.max-snapshot-age-days",  v(cfg.restore().maxSnapshotAgeDays()))
                .withValue("dragonguard.restore.warn-stale",             v(cfg.restore().warnStale()))
                .withValue("dragonguard.metrics.bstats-enabled",         v(cfg.metrics().bstatsEnabled()))
                .withValue("dragonguard.brand.tag",                      v(cfg.brand().tag()))
                .withValue("dragonguard.brand.color",                    v(cfg.brand().color()))
                .withValue("dragonguard.permissions.force-luckperms",    v(cfg.permissions().forceLuckperms()))
                .withValue("dragonguard.permissions.default-op-level",   v(cfg.permissions().defaultOpLevel()))
                .withValue("dragonguard.species-allowlist",              v(cfg.speciesAllowlist()));
        return c.root().render(ConfigRenderOptions.defaults()
                .setOriginComments(false)
                .setComments(false)
                .setJson(false));
    }

    /** Atomically write the rendered HOCON to {@code serverDir/config/dragonguard.conf}. */
    public static void save(Path serverDir, DragonGuardConfig cfg) throws IOException {
        Path file = configFile(serverDir);
        Files.createDirectories(file.getParent());
        Files.writeString(file, render(cfg));
    }

    /** Return a new config with the given key set to the parsed value. */
    public static DragonGuardConfig with(DragonGuardConfig cfg, ConfigKey key, String rawValue) {
        Object parsed = key.parse(rawValue);
        Config base = ConfigFactory.parseString(render(cfg));
        Config updated = base.withValue(key.fullPath(), v(parsed));
        // re-validate via the standard pipeline
        return fromConfig(updated.resolve());
    }

    private static ConfigValue v(Object o) { return ConfigValueFactory.fromAnyRef(o); }
}
