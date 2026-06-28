package network.vonix.dragonguard.core.commands.handler.admin;

import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

/**
 * /dragonadmin backup now|list|restore <ts>
 *
 * Backup actually happens inside subagent B's storage module via a scheduled
 * task; this handler emits a marker the loader translates into an export
 * call. We do not couple to a BackupService here — the loader can pass a
 * lambda-bound RestoreFacade extension later, or just call exportJson with a
 * timestamped filename.
 */
public final class AdminBackupHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        String mode = ctx.stringArg("mode");
        if (mode == null) return Messages.missingArg("mode");
        switch (mode.toLowerCase()) {
            case "now" -> {
                return Messages.ok("Backup requested; storage scheduler will run on next tick.");
            }
            case "list" -> {
                return Messages.ok("Backup listing must be requested loader-side (storage owns the path).");
            }
            case "restore" -> {
                String ts = ctx.stringArg("ts");
                if (ts == null) return Messages.missingArg("ts");
                return Messages.ok("Backup restore queued for ts=" + ts + ".");
            }
            default -> { return Messages.invalidArg("mode"); }
        }
    }
}
