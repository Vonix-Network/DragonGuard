package network.vonix.dragonguard.core.commands.handler.admin;

import network.vonix.dragonguard.core.api.DragonAdapter;
import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.Optional;
import java.util.UUID;

/** /dragonadmin snapshot [<uuid>|all] */
public final class AdminSnapshotHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        DragonAdapter adapter = ctx.services().adapter();
        String mode = ctx.stringArg("mode"); // "all", or null = single uuid
        if ("all".equalsIgnoreCase(mode)) {
            int n = 0;
            for (DragonSnapshot s : adapter.listLoadedDragons()) {
                ctx.services().ledger().upsert(s);
                n++;
            }
            return Messages.ok("Snapshot taken for " + n + " loaded dragon(s).");
        }
        UUID id = ctx.uuidArg("dragon");
        if (id == null) return Messages.missingArg("dragon");
        Optional<DragonSnapshot> snap = adapter.snapshotNow(id);
        if (snap.isEmpty()) return Messages.fail("Dragon " + id + " is not loaded.");
        ctx.services().ledger().upsert(snap.get());
        return Messages.ok("Snapshot stored for " + id + ".");
    }
}
