package network.vonix.dragonguard.core.commands.handler.admin;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.events.DragonEvent;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.Optional;
import java.util.UUID;

/** /dragonadmin set-owner <uuid> <player> */
public final class AdminSetOwnerHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        UUID id = ctx.uuidArg("dragon");
        if (id == null) return Messages.missingArg("dragon");
        UUID target = ctx.uuidArg("target");
        if (target == null) return Messages.missingArg("target");
        Optional<DragonSnapshot> snap = ctx.services().ledger().latest(id);
        if (snap.isEmpty()) return Messages.dragonNotFound(id.toString());
        DragonSnapshot s = snap.get();
        UUID from = s.ownerUuid().orElse(null);
        String name = ctx.services().adapter().resolvePlayerName(target);
        DragonSnapshot updated = new DragonSnapshot(
            s.entityUuid(), s.entityTypeKey(), s.displayName(),
            Optional.of(target), Optional.of(name),
            s.dimensionKey(), s.posX(), s.posY(), s.posZ(),
            s.chunkX(), s.chunkZ(), s.health(), s.maxHealth(),
            s.nbtBlob(), System.currentTimeMillis()
        );
        ctx.services().ledger().upsert(updated);
        ctx.services().ledger().appendEvent(new DragonEvent.OwnerChanged(
            id, System.currentTimeMillis(), from, target));
        return Messages.ok("Owner of " + id + " set to " + name + ".");
    }
}
