package network.vonix.dragonguard.core.commands.handler;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.events.DragonEvent;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** /dragon log <name|uuid>  —  dragonguard.player.log */
public final class PlayerLogHandler implements CommandHandler {
    private static final int LIMIT = 10;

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
        List<DragonEvent> events = ctx.services().ledger().recentEvents(s.entityUuid(), LIMIT);
        if (events.isEmpty()) return Messages.ok("No events for " + s.displayName() + ".");
        List<String> lines = new ArrayList<>();
        lines.add("Recent events for " + s.displayName() + ":");
        for (DragonEvent e : events) {
            lines.add("  " + e.epochMs() + "ms " + e.getClass().getSimpleName());
        }
        return Messages.ok(lines.toArray(new String[0]));
    }
}
