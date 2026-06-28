package network.vonix.dragonguard.core.commands.handler.admin;

import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.events.DragonEvent;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** /dragonadmin trace <uuid> — dumps ALL events for one dragon. */
public final class AdminTraceHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        UUID id = ctx.uuidArg("dragon");
        if (id == null) return Messages.missingArg("dragon");
        List<DragonEvent> events = ctx.services().ledger().recentEvents(id, 200);
        if (events.isEmpty()) return Messages.ok("No events recorded for " + id);
        List<String> lines = new ArrayList<>();
        lines.add("Trace for " + id + " (" + events.size() + " events):");
        for (DragonEvent e : events) {
            lines.add("  " + e.epochMs() + "  " + e.getClass().getSimpleName() + "  " + e);
        }
        return Messages.ok(lines.toArray(new String[0]));
    }
}
