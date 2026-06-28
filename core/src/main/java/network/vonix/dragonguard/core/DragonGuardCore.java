package network.vonix.dragonguard.core;

import network.vonix.dragonguard.core.api.DragonAdapter;
import network.vonix.dragonguard.core.api.LedgerStore;
import network.vonix.dragonguard.core.api.PermsBackend;
import network.vonix.dragonguard.core.commands.CommandHandler.CommandServices;
import network.vonix.dragonguard.core.commands.CommandRouter;
import network.vonix.dragonguard.core.commands.DragonAdminTree;
import network.vonix.dragonguard.core.commands.DragonTree;
import network.vonix.dragonguard.core.commands.RestoreFacade;
import network.vonix.dragonguard.core.config.ConfigLoader;
import network.vonix.dragonguard.core.config.ConfigWatcher;
import network.vonix.dragonguard.core.config.DragonGuardConfig;
import network.vonix.dragonguard.core.perms.PermsBackendFactory;
import network.vonix.dragonguard.core.perms.PermsConfig;
import network.vonix.dragonguard.core.restore.CooldownRegistry;
import network.vonix.dragonguard.core.restore.RestoreService;
import network.vonix.dragonguard.core.restore.StalenessPolicy;
import network.vonix.dragonguard.core.storage.BackupScheduler;
import network.vonix.dragonguard.core.storage.SqliteLedgerStore;
import network.vonix.dragonguard.core.tracker.SweepTicker;
import network.vonix.dragonguard.core.tracker.TrackingPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.function.IntFunction;

/**
 * Central facade for the DragonGuard core engine.
 *
 * <p>The Forge (or any other) loader instantiates ONE of these per server,
 * supplies a {@link DragonAdapter} + an op-level lookup, and uses the resulting
 * router/services to register commands and event hooks.
 *
 * <p>Lifecycle:
 * <ol>
 *   <li>{@link #boot(DragonAdapter, Path, IntFunction)} — call on
 *       {@code ServerAboutToStartEvent}.
 *   <li>{@link #shutdown()} — call on {@code ServerStoppingEvent}.
 * </ol>
 */
public final class DragonGuardCore implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(DragonGuardCore.class);

    private final DragonAdapter adapter;
    private final DragonGuardConfig config;
    private final LedgerStore ledger;
    private final BackupScheduler backupScheduler;
    private final SweepTicker tracker;
    private final RestoreService restoreService;
    private final PermsBackend perms;
    private final CommandRouter playerRouter;
    private final CommandRouter adminRouter;
    private final CommandServices services;
    private final ConfigWatcher configWatcher;

    private DragonGuardCore(DragonAdapter adapter,
                            DragonGuardConfig config,
                            LedgerStore ledger,
                            BackupScheduler backupScheduler,
                            SweepTicker tracker,
                            RestoreService restoreService,
                            PermsBackend perms,
                            ConfigWatcher configWatcher) {
        this.adapter = adapter;
        this.config = config;
        this.ledger = ledger;
        this.backupScheduler = backupScheduler;
        this.tracker = tracker;
        this.restoreService = restoreService;
        this.perms = perms;
        this.configWatcher = configWatcher;

        RestoreFacade facade = new RestoreFacadeAdapter(restoreService);
        this.services = new CommandServices(ledger, adapter, perms, facade);
        this.playerRouter = new CommandRouter(DragonTree.ROOT);
        this.adminRouter  = new CommandRouter(DragonAdminTree.ROOT);
    }

    /**
     * Boot the core. Called once per server start.
     *
     * @param adapter   loader-supplied bridge to live MC entities
     * @param serverDir server root directory (where {@code config/} and the world live)
     * @param opLookup  function that returns the vanilla op level for a player UUID (0-4)
     */
    public static DragonGuardCore boot(DragonAdapter adapter,
                                       Path serverDir,
                                       IntFunction<Integer> opLookup) throws IOException {
        DragonGuardConfig cfg = ConfigLoader.load(serverDir);

        Path dbFile = adapter.worldDir().resolve(cfg.database().file());
        Path backupDir = adapter.worldDir().resolve(cfg.database().backupDir());
        Files.createDirectories(backupDir);

        LedgerStore ledger = new SqliteLedgerStore(dbFile);

        BackupScheduler backups = new BackupScheduler(
            ledger,
            backupDir,
            Duration.ofHours(cfg.database().backupIntervalHours()),
            cfg.database().backupRetainDays()
        );
        backups.start();

        TrackingPolicy policy = TrackingPolicy.of(
            Duration.ofSeconds(cfg.persistence().sweepIntervalSeconds())
        );
        SweepTicker tracker = new SweepTicker(adapter, ledger, policy);
        tracker.start();

        RestoreService restore = new RestoreService(
            adapter,
            ledger,
            new CooldownRegistry(Duration.ofSeconds(cfg.cooldowns().recallSeconds())),
            new StalenessPolicy(cfg.restore().maxSnapshotAgeDays(), cfg.restore().warnStale())
        );

        PermsConfig permsCfg = new PermsConfig(
            !cfg.permissions().forceLuckperms(),  // preferLuckPerms when not forced off
            cfg.permissions().defaultOpLevel(),
            2,  // player tier
            4   // admin tier
        );
        PermsBackend perms = PermsBackendFactory.create(permsCfg, opLookup);

        ConfigWatcher watcher = null;
        try {
            watcher = ConfigWatcher.start(serverDir, newCfg ->
                LOG.info("dragonguard.conf reloaded ({})", newCfg));
        } catch (IOException ioe) {
            LOG.warn("Could not start config watcher: {}", ioe.getMessage());
        }

        LOG.info("DragonGuard core booted — db={} sweep={}s LP={}",
                 dbFile, policy.sweepInterval().toSeconds(), perms.isLuckPermsActive());

        return new DragonGuardCore(adapter, cfg, ledger, backups, tracker,
                                   restore, perms, watcher);
    }

    public CommandRouter playerRouter()    { return playerRouter; }
    public CommandRouter adminRouter()     { return adminRouter;  }
    public CommandServices services()      { return services;     }
    public LedgerStore ledger()            { return ledger;       }
    public SweepTicker tracker()           { return tracker;      }
    public RestoreService restoreService() { return restoreService; }
    public DragonGuardConfig config()      { return config;       }
    public DragonAdapter adapter()         { return adapter;      }
    public PermsBackend perms()            { return perms;        }

    /** Graceful shutdown. Stops sweepers, flushes backups, closes DB. */
    public void shutdown() {
        LOG.info("DragonGuard shutting down");
        try { if (configWatcher  != null) configWatcher.close(); } catch (Exception e) { LOG.warn("watcher close", e); }
        try { tracker.close(); } catch (Exception e) { LOG.warn("tracker stop", e); }
        try { backupScheduler.close(); } catch (Exception e) { LOG.warn("backup close", e); }
        try { ledger.close(); } catch (Exception e) { LOG.warn("ledger close", e); }
    }

    @Override public void close() { shutdown(); }

    /** Adapts subagent D's RestoreService to subagent F's RestoreFacade. */
    private static final class RestoreFacadeAdapter implements RestoreFacade {
        private final RestoreService inner;
        RestoreFacadeAdapter(RestoreService inner) { this.inner = inner; }

        @Override public Result restoreAtCaller(UUID dragon, UUID caller) {
            var r = inner.restoreAtLastKnown(dragon, caller, false);
            return r.ok()
                ? Result.ok(r.newEntityUuid().orElse(null), describe(r))
                : Result.fail(reasonOrUnknown(r));
        }

        @Override public Result restoreToOwner(UUID dragon, UUID admin) {
            var r = inner.restoreToOwner(dragon, admin, true);
            return r.ok()
                ? Result.ok(r.newEntityUuid().orElse(null), describe(r))
                : Result.fail(reasonOrUnknown(r));
        }

        @Override public Result restoreAt(UUID dragon, UUID admin, String dim,
                                          double x, double y, double z) {
            var r = inner.restoreAtCoords(dragon, dim, x, y, z, admin, true);
            return r.ok()
                ? Result.ok(r.newEntityUuid().orElse(null), describe(r))
                : Result.fail(reasonOrUnknown(r));
        }

        @Override public BatchResult restoreAllForPlayer(UUID player, UUID admin) {
            var rep = inner.restoreAll(player, admin);
            int ok = rep.succeeded();
            int fail = rep.attempted() - ok;
            return new BatchResult(ok, fail, "restored " + ok + " / " + rep.attempted());
        }

        private static String describe(network.vonix.dragonguard.core.restore.RestoreResult r) {
            return r.warning() != null ? "ok (" + r.warning() + ")" : "ok";
        }

        private static String reasonOrUnknown(network.vonix.dragonguard.core.restore.RestoreResult r) {
            return r.reason() != null ? r.reason() : "unknown";
        }
    }
}
