package network.vonix.dragonguard.core.commands.handler;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.api.LedgerStore;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.events.DragonEvent;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.Optional;

/** /dragon rename <name|uuid> <newName>  —  dragonguard.player.rename */
public final class PlayerRenameHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        String token = ctx.stringArg("dragon");
        String newName = ctx.stringArg("name");
        if (token == null || token.isBlank()) return Messages.missingArg("dragon");
        if (newName == null || newName.isBlank()) return Messages.missingArg("name");
        if (newName.length() > 48) return Messages.fail("Name must be 48 chars or fewer.");

        Optional<DragonSnapshot> snap = HandlerSupport.resolveDragon(ctx, token);
        if (snap.isEmpty()) return Messages.dragonNotFound(token);
        DragonSnapshot s = snap.get();
        if (!ctx.isConsole() && !HandlerSupport.isOwnerOrBypass(ctx, s)) {
            return Messages.notOwner();
        }

        String oldName = s.displayName();
        DragonSnapshot updated = new DragonSnapshot(
            s.entityUuid(), s.entityTypeKey(), newName,
            s.ownerUuid(), s.ownerName(),
            s.dimensionKey(), s.posX(), s.posY(), s.posZ(),
            s.chunkX(), s.chunkZ(), s.health(), s.maxHealth(),
            s.nbtBlob(), System.currentTimeMillis()
        );
        LedgerStore ledger = ctx.services().ledger();
        ledger.upsert(updated);
        ledger.appendEvent(new DragonEvent.Renamed(
            s.entityUuid(), System.currentTimeMillis(), oldName, newName));
        return Messages.ok("Renamed " + oldName + " → " + newName);
    }
}
