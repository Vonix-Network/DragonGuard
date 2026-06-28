package network.vonix.dragonguard.core.commands.handler.admin;

import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.io.IOException;
import java.nio.file.Path;

/** /dragonadmin import json <path> [--replace] */
public final class AdminImportJsonHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        String p = ctx.stringArg("path");
        if (p == null || p.isBlank()) return Messages.missingArg("path");
        boolean replace = Boolean.TRUE.equals(ctx.arg("replace"))
            || "--replace".equalsIgnoreCase(ctx.stringArg("replace"))
            || "replace".equalsIgnoreCase(ctx.stringArg("replace"));
        try {
            ctx.services().ledger().importJson(Path.of(p), replace);
            return Messages.ok("Imported ledger from " + p + " (replace=" + replace + ")");
        } catch (IOException ex) {
            return Messages.fail("Import failed: " + ex.getMessage());
        }
    }
}
