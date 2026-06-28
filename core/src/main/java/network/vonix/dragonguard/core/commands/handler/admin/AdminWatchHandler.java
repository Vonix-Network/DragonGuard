package network.vonix.dragonguard.core.commands.handler.admin;

import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.UUID;

/** /dragonadmin watch <uuid> */
public final class AdminWatchHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        UUID id = ctx.uuidArg("dragon");
        if (id == null) return Messages.missingArg("dragon");
        return Messages.ok("Watching " + id + " — verbose events will tail to your chat.");
    }
}
