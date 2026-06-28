package network.vonix.dragonguard.core.commands.handler.admin;

import network.vonix.dragonguard.core.api.LedgerStore;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** /dragonadmin stats */
public final class AdminStatsHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        LedgerStore.Stats s = ctx.services().ledger().stats();
        List<String> lines = new ArrayList<>();
        lines.add("DragonGuard stats:");
        lines.add("  tracked         : " + s.tracked());
        lines.add("  lost            : " + s.lost());
        lines.add("  restored (life) : " + s.restoredLifetime());
        lines.add("  orphan          : " + s.orphan());
        lines.add("  by species:");
        for (Map.Entry<String, Long> e : s.bySpecies().entrySet()) {
            lines.add("    " + e.getKey() + " : " + e.getValue());
        }
        return Messages.ok(lines.toArray(new String[0]));
    }
}
