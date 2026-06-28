package network.vonix.dragonguard.core.commands.handler;

import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

/** /dragon transfer deny  —  dragonguard.player.transfer */
public final class PlayerTransferDenyHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        if (ctx.isConsole()) return Messages.playerOnly();
        return Messages.ok("Transfer denied.");
    }
}
