package network.vonix.dragonguard.core.commands.handler.admin;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.events.DragonEvent;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.Optional;
import java.util.UUID;

/** /dragonadmin set-immortal <uuid> on|off */
public final class AdminSetImmortalHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        UUID id = ctx.uuidArg("dragon");
        if (id == null) return Messages.missingArg("dragon");
        String mode = ctx.stringArg("mode");
        if (mode == null) return Messages.missingArg("mode");
        boolean on;
        switch (mode.toLowerCase()) {
            case "on", "true", "yes"  -> on = true;
            case "off", "false", "no" -> on = false;
            default -> { return Messages.invalidArg("mode"); }
        }
        boolean ok = ctx.services().adapter().setPersistenceRequired(id, on);
        if (!ok) return Messages.fail("Dragon not loaded: " + id);
        ctx.services().ledger().appendEvent(new DragonEvent.PersistenceForced(
            id, System.currentTimeMillis(), on));
        return Messages.ok("Immortal flag " + (on ? "ENABLED" : "DISABLED") + " for " + id);
    }
}
