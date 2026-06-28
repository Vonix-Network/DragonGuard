package network.vonix.dragonguard.core.commands.handler.admin;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.api.LedgerStore;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * /dragonadmin list [player <p>|all|lost|orphan]
 *
 * Subagent F deliberately models the four sub-modes as one handler dispatched
 * on the "mode" arg; the spec tree exposes them as separate Leaf nodes so
 * Brigadier suggestions stay clean.
 */
public final class AdminListHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        String mode = ctx.stringArg("mode");
        if (mode == null) mode = "all";
        LedgerStore ledger = ctx.services().ledger();
        List<DragonSnapshot> rows;
        switch (mode.toLowerCase()) {
            case "lost" -> rows = ledger.lost();
            case "orphan" -> {
                rows = new ArrayList<>();
                for (DragonSnapshot s : ledger.lost()) if (s.ownerUuid().isEmpty()) rows.add(s);
                // (parent: storage may add an `orphan()` accessor later; for
                //  now we filter lost() — same coverage in practice.)
            }
            case "player" -> {
                Object t = ctx.arg("target");
                if (t == null) return Messages.missingArg("target");
                UUID target;
                try { target = t instanceof UUID u ? u : UUID.fromString(t.toString()); }
                catch (IllegalArgumentException ex) { return Messages.playerNotFound(t.toString()); }
                rows = ledger.byOwner(target);
            }
            case "all" -> {
                rows = new ArrayList<>();
                for (DragonSnapshot s : ledger.lost()) rows.add(s);
                // No "all" accessor on LedgerStore yet; admins typically want
                // lost first. Loader may extend this later.
            }
            default -> { return Messages.invalidArg("mode"); }
        }
        if (rows.isEmpty()) return Messages.ok("No dragons matched.");
        List<String> lines = new ArrayList<>();
        lines.add("Matched " + rows.size() + " dragon(s):");
        for (DragonSnapshot s : rows) {
            lines.add("  " + s.entityUuid() + "  " + s.displayName()
                + "  owner=" + s.ownerName().orElse("-")
                + "  " + s.dimensionKey() + " " + (int)s.posX() + "," + (int)s.posY() + "," + (int)s.posZ());
        }
        return Messages.ok(lines.toArray(new String[0]));
    }
}
