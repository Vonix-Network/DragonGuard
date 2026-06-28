package network.vonix.dragonguard.core.commands.handler;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.events.DragonEvent;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.Optional;

/**
 * /dragon protect <name|uuid> on|off  —  dragonguard.player.protect
 *
 * "Protect" = force PersistenceRequired on the entity so vanilla / LetMeDespawn
 * can't cull it.
 */
public final class PlayerProtectHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        String token = ctx.stringArg("dragon");
        String mode  = ctx.stringArg("mode");
        if (token == null || token.isBlank()) return Messages.missingArg("dragon");
        if (mode == null || mode.isBlank())   return Messages.missingArg("mode");
        boolean enable;
        switch (mode.toLowerCase()) {
            case "on", "true", "yes"  -> enable = true;
            case "off", "false", "no" -> enable = false;
            default -> { return Messages.invalidArg("mode"); }
        }

        Optional<DragonSnapshot> snap = HandlerSupport.resolveDragon(ctx, token);
        if (snap.isEmpty()) return Messages.dragonNotFound(token);
        DragonSnapshot s = snap.get();
        if (!ctx.isConsole() && !HandlerSupport.isOwnerOrBypass(ctx, s)) {
            return Messages.notOwner();
        }

        boolean ok = ctx.services().adapter().setPersistenceRequired(s.entityUuid(), enable);
        if (!ok) return Messages.fail("Cannot set persistence — dragon is not loaded.");
        ctx.services().ledger().appendEvent(new DragonEvent.PersistenceForced(
            s.entityUuid(), System.currentTimeMillis(), enable));
        return Messages.ok(s.displayName() + " protection " + (enable ? "ENABLED" : "DISABLED") + ".");
    }
}
