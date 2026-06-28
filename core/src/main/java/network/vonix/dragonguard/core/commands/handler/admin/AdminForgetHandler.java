package network.vonix.dragonguard.core.commands.handler.admin;

import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.events.DragonEvent;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.UUID;

/** /dragonadmin forget <uuid> [confirm] */
public final class AdminForgetHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        UUID id = ctx.uuidArg("dragon");
        if (id == null) return Messages.missingArg("dragon");
        boolean confirm = Boolean.TRUE.equals(ctx.arg("confirm"))
            || "confirm".equalsIgnoreCase(ctx.stringArg("confirm"));
        if (!confirm) {
            return Messages.fail("Irreversible. Re-run with `confirm` to drop " + id + " from ledger.");
        }
        ctx.services().ledger().forget(id);
        ctx.services().ledger().appendEvent(new DragonEvent.AdminAction(
            id, System.currentTimeMillis(), ctx.sender(), "forget", "ledger row dropped"));
        return Messages.ok("Forgot " + id + ".");
    }
}
