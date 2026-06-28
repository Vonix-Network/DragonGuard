package network.vonix.dragonguard.core.commands.handler.admin;

import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

/** /dragonadmin debug dump */
public final class AdminDebugDumpHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        return Messages.ok(
            "DragonGuard debug dump:",
            "  ledger:   " + ctx.services().ledger().getClass().getName(),
            "  adapter:  " + ctx.services().adapter().getClass().getName(),
            "  perms:    " + ctx.services().perms().getClass().getName()
                + " (LP=" + ctx.services().perms().isLuckPermsActive() + ")",
            "  restore:  " + (ctx.services().restore() == null
                ? "(unbound)"
                : ctx.services().restore().getClass().getName()),
            "  worldDir: " + ctx.services().adapter().worldDir()
        );
    }
}
