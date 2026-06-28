package network.vonix.dragonguard.core.commands.handler;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.Optional;

/**
 * /dragon locate <name|uuid>  —  dragonguard.player.locate
 *
 * Identical surface to /find but loader is expected to additionally point a
 * compass / lodestone; core just confirms target + returns coords.
 */
public final class PlayerLocateHandler implements CommandHandler {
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
            "Compass now points to " + s.displayName()
                + " in " + s.dimensionKey()
                + " at " + (int)s.posX() + "," + (int)s.posY() + "," + (int)s.posZ()
        );
    }
}
