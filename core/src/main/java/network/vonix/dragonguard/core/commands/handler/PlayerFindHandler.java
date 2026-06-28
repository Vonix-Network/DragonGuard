package network.vonix.dragonguard.core.commands.handler;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.Optional;

/** /dragon find <name|uuid>  —  dragonguard.player.find */
public final class PlayerFindHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        String token = ctx.stringArg("dragon");
        if (token == null || token.isBlank()) return Messages.missingArg("dragon");
        Optional<DragonSnapshot> snap = HandlerSupport.resolveDragon(ctx, token);
        if (snap.isEmpty()) return Messages.dragonNotFound(token);
        DragonSnapshot s = snap.get();
        if (!ctx.isConsole() && !HandlerSupport.isOwnerOrBypass(ctx, s)) {
            return Messages.notOwner();
        }
        return Messages.ok(
            s.displayName() + " is at " + s.dimensionKey() + " "
                + (int)s.posX() + "," + (int)s.posY() + "," + (int)s.posZ()
        );
    }
}
