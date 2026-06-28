package network.vonix.dragonguard.core.commands.handler;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.events.DragonEvent;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.Optional;

/** /dragon disown <name|uuid>  —  dragonguard.player.disown */
public final class PlayerDisownHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        if (ctx.isConsole()) return Messages.playerOnly();
        String token = ctx.stringArg("dragon");
        if (token == null || token.isBlank()) return Messages.missingArg("dragon");
        Optional<DragonSnapshot> snap = HandlerSupport.resolveDragon(ctx, token);
        if (snap.isEmpty()) return Messages.dragonNotFound(token);
        DragonSnapshot s = snap.get();
        if (!HandlerSupport.isOwnerOrBypass(ctx, s)) return Messages.notOwner();

        DragonSnapshot updated = new DragonSnapshot(
            s.entityUuid(), s.entityTypeKey(), s.displayName(),
            Optional.empty(), Optional.empty(),
            s.dimensionKey(), s.posX(), s.posY(), s.posZ(),
            s.chunkX(), s.chunkZ(), s.health(), s.maxHealth(),
            s.nbtBlob(), System.currentTimeMillis()
        );
        ctx.services().ledger().upsert(updated);
        ctx.services().ledger().appendEvent(new DragonEvent.OwnerChanged(
            s.entityUuid(), System.currentTimeMillis(), ctx.sender(), null));
        return Messages.ok(s.displayName() + " has been disowned.");
    }
}
