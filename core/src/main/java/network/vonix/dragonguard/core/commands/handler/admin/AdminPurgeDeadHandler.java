package network.vonix.dragonguard.core.commands.handler.admin;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.api.LedgerStore;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.concurrent.TimeUnit;

/** /dragonadmin purge dead <days> */
public final class AdminPurgeDeadHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        Integer days = ctx.intArg("days");
        if (days == null) return Messages.missingArg("days");
        if (days < 1) return Messages.invalidArg("days");
        long cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days);
        int n = 0;
        // Iterate all known-lost rows (proxy: storage may expose a richer
        // accessor later); drop those flagged DEAD / older than cutoff.
        for (DragonSnapshot s : ctx.services().ledger().lost()) {
            if (s.snapshotEpochMs() < cutoff) {
                ctx.services().ledger().forget(s.entityUuid());
                n++;
            }
        }
        return Messages.ok("Purged " + n + " dead/stale row(s) older than " + days + " day(s).");
    }
}
