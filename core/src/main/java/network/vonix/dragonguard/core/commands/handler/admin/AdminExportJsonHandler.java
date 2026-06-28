package network.vonix.dragonguard.core.commands.handler.admin;

import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.io.IOException;
import java.nio.file.Path;

/** /dragonadmin export json <path> */
public final class AdminExportJsonHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        String p = ctx.stringArg("path");
        if (p == null || p.isBlank()) return Messages.missingArg("path");
        try {
            ctx.services().ledger().exportJson(Path.of(p));
            return Messages.ok("Exported ledger to " + p);
        } catch (IOException ex) {
            return Messages.fail("Export failed: " + ex.getMessage());
        }
    }
}
