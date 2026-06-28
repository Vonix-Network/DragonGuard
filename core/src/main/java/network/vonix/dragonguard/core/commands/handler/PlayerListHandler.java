package network.vonix.dragonguard.core.commands.handler;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.api.LedgerStore;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.ArrayList;
import java.util.List;

/** /dragon list [page]  —  permission: dragonguard.player.list */
public final class PlayerListHandler implements CommandHandler {
    private static final int PAGE_SIZE = 8;

    @Override
    public CommandResult execute(CommandContext ctx) {
        if (ctx.isConsole()) return Messages.playerOnly();
        int page = ctx.intArg("page") == null ? 1 : Math.max(1, ctx.intArg("page"));
        List<DragonSnapshot> all = ctx.services().ledger().byOwner(ctx.sender());
        if (all.isEmpty()) {
            return Messages.ok("You have no tracked dragons.");
        }
        int totalPages = Math.max(1, (all.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        if (page > totalPages) page = totalPages;
        int from = (page - 1) * PAGE_SIZE;
        int to = Math.min(all.size(), from + PAGE_SIZE);
        List<String> lines = new ArrayList<>();
        lines.add("Your dragons (page " + page + "/" + totalPages + ", " + all.size() + " total):");
        for (int i = from; i < to; i++) {
            DragonSnapshot s = all.get(i);
            lines.add("  - " + s.displayName() + " [" + shortId(s.entityUuid().toString())
                + "] " + s.entityTypeKey()
                + " @ " + s.dimensionKey() + " (" + (int)s.posX() + "," + (int)s.posY() + "," + (int)s.posZ() + ")");
        }
        return Messages.ok(lines.toArray(new String[0]));
    }

    private static String shortId(String uuid) {
        return uuid.length() >= 8 ? uuid.substring(0, 8) : uuid;
    }
}
