package network.vonix.dragonguard.core.commands.handler.admin;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.events.DragonEvent;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** /dragonadmin audit [player <p>] — dumps recent admin actions across the ledger. */
public final class AdminAuditHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        UUID player = ctx.uuidArg("target"); // optional
        List<String> lines = new ArrayList<>();
        if (player != null) {
            List<DragonSnapshot> owned = ctx.services().ledger().byOwner(player);
            lines.add("Audit for " + player + " (" + owned.size() + " dragons):");
            for (DragonSnapshot s : owned) {
                for (DragonEvent e : ctx.services().ledger().recentEvents(s.entityUuid(), 5)) {
                    lines.add("  " + e.epochMs() + "  " + s.displayName() + "  "
                        + e.getClass().getSimpleName());
                }
            }
        } else {
            lines.add("Server-wide audit (recent admin actions):");
            for (DragonSnapshot s : ctx.services().ledger().lost()) {
                for (DragonEvent e : ctx.services().ledger().recentEvents(s.entityUuid(), 3)) {
                    if (e instanceof DragonEvent.AdminAction || e instanceof DragonEvent.Restored
                        || e instanceof DragonEvent.OwnerChanged) {
                        lines.add("  " + e.epochMs() + "  " + s.entityUuid() + "  "
                            + e.getClass().getSimpleName());
                    }
                }
            }
        }
        return Messages.ok(lines.toArray(new String[0]));
    }
}
