package network.vonix.dragonguard.core.commands.handler.admin;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.Optional;
import java.util.UUID;

/** /dragonadmin info <uuid> */
public final class AdminInfoHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        UUID id = ctx.uuidArg("dragon");
        if (id == null) return Messages.missingArg("dragon");
        Optional<DragonSnapshot> snap = ctx.services().ledger().latest(id);
        if (snap.isEmpty()) return Messages.dragonNotFound(id.toString());
        DragonSnapshot s = snap.get();
        return Messages.ok(
            "Dragon: " + s.displayName() + " [" + s.entityUuid() + "]",
            "  Species: " + s.entityTypeKey(),
            "  Owner UUID: " + s.ownerUuid().map(UUID::toString).orElse("-"),
            "  Owner Name: " + s.ownerName().orElse("-"),
            "  Pos:     " + s.dimensionKey() + " " + s.posX() + "," + s.posY() + "," + s.posZ(),
            "  Chunk:   " + s.chunkX() + "," + s.chunkZ(),
            "  Health:  " + s.health() + "/" + s.maxHealth(),
            "  NBT len: " + (s.nbtBlob() == null ? 0 : s.nbtBlob().length) + " bytes",
            "  Snapshot: " + s.snapshotEpochMs() + "ms"
        );
    }
}
