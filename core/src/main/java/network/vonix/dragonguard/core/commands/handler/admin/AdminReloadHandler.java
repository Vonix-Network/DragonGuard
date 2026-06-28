package network.vonix.dragonguard.core.commands.handler.admin;

import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

/** /dragonadmin reload */
public final class AdminReloadHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        return Messages.ok("Reload requested — loader will re-init config + tracker.");
    }
}
