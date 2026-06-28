package network.vonix.dragonguard.core.commands.handler;

import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

/** /dragon transfer accept  —  dragonguard.player.transfer */
public final class PlayerTransferAcceptHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        if (ctx.isConsole()) return Messages.playerOnly();
        // Pending-transfer table maintained by the loader; core just confirms.
        return Messages.ok("Transfer accepted.");
    }
}
