package network.vonix.dragonguard.core.commands.handler.admin;

import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.RestoreFacade;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.UUID;

/** /dragonadmin restore-all <player> */
public final class AdminRestoreAllHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        UUID target = ctx.uuidArg("target");
        if (target == null) return Messages.missingArg("target");
        RestoreFacade restore = ctx.services().restore();
        if (restore == null) return Messages.fail("Restore service not bound.");
        RestoreFacade.BatchResult br = restore.restoreAllForPlayer(target, ctx.sender());
        return Messages.ok("Restored " + br.restored() + " dragon(s) for " + target
            + " (" + br.failed() + " failed). " + br.detail());
    }
}
