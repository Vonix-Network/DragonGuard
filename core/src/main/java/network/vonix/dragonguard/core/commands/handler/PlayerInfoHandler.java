package network.vonix.dragonguard.core.commands.handler;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.Optional;
import java.util.UUID;

/** /dragon info <name|uuid>  —  dragonguard.player.info */
public final class PlayerInfoHandler implements CommandHandler {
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
        String owner = s.ownerName().orElseGet(() ->
            s.ownerUuid().map(UUID::toString).orElse("<unowned>"));
        return Messages.ok(
            "Dragon: " + s.displayName() + " [" + s.entityUuid() + "]",
            "  Species: " + s.entityTypeKey(),
            "  Owner:   " + owner,
            "  Pos:     " + s.dimensionKey() + " " + (int)s.posX() + "," + (int)s.posY() + "," + (int)s.posZ(),
            "  Health:  " + s.health() + "/" + s.maxHealth(),
            "  Last seen: " + s.snapshotEpochMs() + "ms"
        );
    }
}
