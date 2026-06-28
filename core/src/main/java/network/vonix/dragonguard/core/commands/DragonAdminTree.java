package network.vonix.dragonguard.core.commands;

import network.vonix.dragonguard.core.commands.CommandSpec.ArgSpec;
import network.vonix.dragonguard.core.commands.CommandSpec.ArgType;
import network.vonix.dragonguard.core.commands.CommandSpec.Branch;
import network.vonix.dragonguard.core.commands.CommandSpec.Leaf;
import network.vonix.dragonguard.core.commands.handler.admin.*;

import java.util.List;

/**
 * The /dragonadmin command tree (subagent F authoritative).
 * Permission strings are quoted verbatim from SHARED-CONTRACTS.md §4.
 */
public final class DragonAdminTree {
    private DragonAdminTree() {}

    public static final CommandSpec ROOT = build();

    private static CommandSpec build() {

        Branch list = new Branch(
            "list", "dragonguard.admin.list",
            "List dragons across the ledger",
            List.of(
                new Leaf("player", "dragonguard.admin.list",
                    "List dragons owned by one player",
                    List.of(new ArgSpec("target", ArgType.PLAYER, false, "Player"),
                            new ArgSpec("mode",   ArgType.STRING, false, "literal `player`")),
                    AdminListHandler.class),
                new Leaf("all", "dragonguard.admin.list",
                    "List every tracked dragon",
                    List.of(new ArgSpec("mode", ArgType.STRING, false, "literal `all`")),
                    AdminListHandler.class),
                new Leaf("lost", "dragonguard.admin.list",
                    "List dragons currently flagged LOST",
                    List.of(new ArgSpec("mode", ArgType.STRING, false, "literal `lost`")),
                    AdminListHandler.class),
                new Leaf("orphan", "dragonguard.admin.list",
                    "List dragons with no owner",
                    List.of(new ArgSpec("mode", ArgType.STRING, false, "literal `orphan`")),
                    AdminListHandler.class)
            ));

        Leaf info = new Leaf(
            "info", "dragonguard.admin.list",
            "Inspect a dragon row",
            List.of(new ArgSpec("dragon", ArgType.UUID, false, "Dragon UUID")),
            AdminInfoHandler.class);

        Leaf audit = new Leaf(
            "audit", "dragonguard.admin.audit",
            "Show recent admin actions",
            List.of(new ArgSpec("target", ArgType.PLAYER, true, "Optional player filter")),
            AdminAuditHandler.class);

        Leaf trace = new Leaf(
            "trace", "dragonguard.admin.trace",
            "Dump all events for a dragon",
            List.of(new ArgSpec("dragon", ArgType.UUID, false, "Dragon UUID")),
            AdminTraceHandler.class);

        Branch restore = new Branch(
            "restore", "dragonguard.admin.restore",
            "Restore a stored dragon",
            List.of(
                new Leaf("at-caller", "dragonguard.admin.restore",
                    "Restore at the caller",
                    List.of(new ArgSpec("dragon", ArgType.UUID, false, "Dragon UUID"),
                            new ArgSpec("mode",   ArgType.STRING, false, "literal `at-caller`")),
                    AdminRestoreHandler.class),
                new Leaf("to-owner", "dragonguard.admin.restore.elsewhere",
                    "Restore at the dragon's owner",
                    List.of(new ArgSpec("dragon", ArgType.UUID, false, "Dragon UUID"),
                            new ArgSpec("mode",   ArgType.STRING, false, "literal `to-owner`")),
                    AdminRestoreHandler.class),
                new Leaf("at", "dragonguard.admin.restore.elsewhere",
                    "Restore at explicit coords",
                    List.of(new ArgSpec("dragon", ArgType.UUID, false, "Dragon UUID"),
                            new ArgSpec("mode",   ArgType.STRING, false, "literal `at`"),
                            new ArgSpec("dim",    ArgType.DIMENSION, false, "Dimension key"),
                            new ArgSpec("x", ArgType.INT, false, "x"),
                            new ArgSpec("y", ArgType.INT, false, "y"),
                            new ArgSpec("z", ArgType.INT, false, "z")),
                    AdminRestoreHandler.class)
            ));

        Leaf restoreAll = new Leaf(
            "restore-all", "dragonguard.admin.restoreall",
            "Restore every lost dragon for a player",
            List.of(new ArgSpec("target", ArgType.PLAYER, false, "Player")),
            AdminRestoreAllHandler.class);

        Branch snapshot = new Branch(
            "snapshot", "dragonguard.admin.snapshot",
            "Snapshot loaded dragons",
            List.of(
                new Leaf("one", "dragonguard.admin.snapshot",
                    "Snapshot a single loaded dragon",
                    List.of(new ArgSpec("dragon", ArgType.UUID, false, "Dragon UUID")),
                    AdminSnapshotHandler.class),
                new Leaf("all", "dragonguard.admin.snapshot",
                    "Snapshot every loaded dragon",
                    List.of(new ArgSpec("mode", ArgType.STRING, false, "literal `all`")),
                    AdminSnapshotHandler.class)
            ));

        Branch setImmortal = new Branch(
            "set-immortal", "dragonguard.admin.setimmortal",
            "Toggle persistence on a dragon",
            List.of(
                new Leaf("on", "dragonguard.admin.setimmortal",
                    "Set PersistenceRequired=true",
                    List.of(new ArgSpec("dragon", ArgType.UUID, false, "Dragon UUID"),
                            new ArgSpec("mode",   ArgType.STRING, false, "literal `on`")),
                    AdminSetImmortalHandler.class),
                new Leaf("off", "dragonguard.admin.setimmortal",
                    "Set PersistenceRequired=false",
                    List.of(new ArgSpec("dragon", ArgType.UUID, false, "Dragon UUID"),
                            new ArgSpec("mode",   ArgType.STRING, false, "literal `off`")),
                    AdminSetImmortalHandler.class)
            ));

        Leaf setOwner = new Leaf(
            "set-owner", "dragonguard.admin.setowner",
            "Reassign a dragon's owner",
            List.of(new ArgSpec("dragon", ArgType.UUID,   false, "Dragon UUID"),
                    new ArgSpec("target", ArgType.PLAYER, false, "New owner")),
            AdminSetOwnerHandler.class);

        Leaf forget = new Leaf(
            "forget", "dragonguard.admin.forget",
            "Drop a dragon row from the ledger (irreversible)",
            List.of(new ArgSpec("dragon",  ArgType.UUID,   false, "Dragon UUID"),
                    new ArgSpec("confirm", ArgType.STRING, true,  "literal `confirm`")),
            AdminForgetHandler.class);

        Branch purge = new Branch(
            "purge", "dragonguard.admin.purge",
            "Bulk purge",
            List.of(
                new Leaf("dead", "dragonguard.admin.purge",
                    "Purge dead/stale rows older than N days",
                    List.of(new ArgSpec("days", ArgType.INT, false, "Age threshold")),
                    AdminPurgeDeadHandler.class)
            ));

        Branch export = new Branch(
            "export", "dragonguard.admin.export",
            "Export ledger",
            List.of(
                new Leaf("json", "dragonguard.admin.export",
                    "Export to a JSON file",
                    List.of(new ArgSpec("path", ArgType.STRING, false, "Output path")),
                    AdminExportJsonHandler.class)
            ));

        Branch importBranch = new Branch(
            "import", "dragonguard.admin.import",
            "Import ledger",
            List.of(
                new Leaf("json", "dragonguard.admin.import",
                    "Import from a JSON file",
                    List.of(new ArgSpec("path",    ArgType.STRING, false, "Input path"),
                            new ArgSpec("replace", ArgType.STRING, true,  "literal `--replace`")),
                    AdminImportJsonHandler.class)
            ));

        Branch backup = new Branch(
            "backup", "dragonguard.admin.backup",
            "Backup operations",
            List.of(
                new Leaf("now", "dragonguard.admin.backup",
                    "Trigger a backup immediately",
                    List.of(new ArgSpec("mode", ArgType.STRING, false, "literal `now`")),
                    AdminBackupHandler.class),
                new Leaf("list", "dragonguard.admin.backup",
                    "List available backups",
                    List.of(new ArgSpec("mode", ArgType.STRING, false, "literal `list`")),
                    AdminBackupHandler.class),
                new Leaf("restore", "dragonguard.admin.backup",
                    "Restore from a backup timestamp",
                    List.of(new ArgSpec("mode", ArgType.STRING, false, "literal `restore`"),
                            new ArgSpec("ts",   ArgType.STRING, false, "Backup timestamp")),
                    AdminBackupHandler.class)
            ));

        Branch config = new Branch(
            "config", "dragonguard.admin.config",
            "Config operations",
            List.of(
                new Leaf("get", "dragonguard.admin.config",
                    "Get a config key",
                    List.of(new ArgSpec("mode", ArgType.STRING, false, "literal `get`"),
                            new ArgSpec("key",  ArgType.STRING, false, "Dotted config key")),
                    AdminConfigHandler.class),
                new Leaf("set", "dragonguard.admin.config",
                    "Set a config key",
                    List.of(new ArgSpec("mode",  ArgType.STRING, false, "literal `set`"),
                            new ArgSpec("key",   ArgType.STRING, false, "Dotted config key"),
                            new ArgSpec("value", ArgType.STRING, false, "New value")),
                    AdminConfigHandler.class),
                new Leaf("reload", "dragonguard.admin.config",
                    "Reload config from disk",
                    List.of(new ArgSpec("mode", ArgType.STRING, false, "literal `reload`")),
                    AdminConfigHandler.class)
            ));

        Leaf stats = new Leaf(
            "stats", "dragonguard.admin.stats",
            "Ledger summary stats",
            List.of(), AdminStatsHandler.class);

        Leaf watch = new Leaf(
            "watch", "dragonguard.admin.watch",
            "Tail verbose events for a dragon",
            List.of(new ArgSpec("dragon", ArgType.UUID, false, "Dragon UUID")),
            AdminWatchHandler.class);

        Leaf unwatch = new Leaf(
            "unwatch", "dragonguard.admin.watch",
            "Stop tailing events",
            List.of(new ArgSpec("dragon", ArgType.UUID, false, "Dragon UUID")),
            AdminUnwatchHandler.class);

        Branch debug = new Branch(
            "debug", "dragonguard.admin.debug",
            "Debug utilities",
            List.of(
                new Leaf("dump", "dragonguard.admin.debug",
                    "Dump bound service classes",
                    List.of(), AdminDebugDumpHandler.class)
            ));

        Leaf reload = new Leaf(
            "reload", "dragonguard.admin.reload",
            "Reload modules",
            List.of(), AdminReloadHandler.class);

        return new Branch(
            "dragonadmin", "dragonguard.admin.*",
            "DragonGuard admin command",
            List.of(list, info, audit, trace, restore, restoreAll, snapshot,
                    setImmortal, setOwner, forget, purge, export, importBranch,
                    backup, config, stats, watch, unwatch, debug, reload));
    }
}
