package network.vonix.dragonguard.core.commands.handler;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.Optional;
import java.util.UUID;

/** /dragon transfer initiate <dragon> <player>  —  dragonguard.player.transfer */
public final class PlayerTransferInitiateHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        if (ctx.isConsole()) return Messages.playerOnly();
        String token = ctx.stringArg("dragon");
        Object tgt   = ctx.arg("target");
        if (token == null || token.isBlank()) return Messages.missingArg("dragon");
        if (tgt == null) return Messages.missingArg("target");
        UUID target;
        if (tgt instanceof UUID u) target = u;
        else {
            try { target = UUID.fromString(tgt.toString()); }
            catch (IllegalArgumentException ex) { return Messages.playerNotFound(tgt.toString()); }
        }

        Optional<DragonSnapshot> snap = HandlerSupport.resolveDragon(ctx, token);
        if (snap.isEmpty()) return Messages.dragonNotFound(token);
        DragonSnapshot s = snap.get();
        if (!HandlerSupport.isOwnerOrBypass(ctx, s)) return Messages.notOwner();
        if (target.equals(ctx.sender())) return Messages.fail("You already own that dragon.");

        String name = ctx.services().adapter().resolvePlayerName(target);
        return Messages.ok(
            "Transfer offered to " + name + " for " + s.displayName() + ".",
            "They must run `/dragon transfer accept` within 60s."
        );
    }
}
