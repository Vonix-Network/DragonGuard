package network.vonix.dragonguard.core.commands.handler.admin;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.RestoreFacade;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.Optional;
import java.util.UUID;

/**
 * /dragonadmin restore <uuid> [at <x> <y> <z> [dim]| to-owner]
 *
 * Three sub-modes share one handler; "mode" arg picks the path.
 *  - missing or "at-caller": restore at caller's location (RestoreFacade.restoreAtCaller)
 *  - "to-owner"            : restore at the dragon's stored owner
 *  - "at"                  : explicit coords (+dim)
 */
public final class AdminRestoreHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        UUID id = ctx.uuidArg("dragon");
        if (id == null) return Messages.missingArg("dragon");
        Optional<DragonSnapshot> snap = ctx.services().ledger().latest(id);
        if (snap.isEmpty()) return Messages.dragonNotFound(id.toString());

        RestoreFacade restore = ctx.services().restore();
        if (restore == null) return Messages.fail("Restore service not bound.");

        String mode = ctx.stringArg("mode");
        if (mode == null) mode = "at-caller";

        RestoreFacade.Result r;
        switch (mode.toLowerCase()) {
            case "at-caller" -> r = restore.restoreAtCaller(id, ctx.sender());
            case "to-owner"  -> r = restore.restoreToOwner(id, ctx.sender());
            case "at" -> {
                String dim = ctx.stringArg("dim");
                Integer x = ctx.intArg("x");
                Integer y = ctx.intArg("y");
                Integer z = ctx.intArg("z");
                if (dim == null || x == null || y == null || z == null) {
                    return Messages.missingArg("coords");
                }
                r = restore.restoreAt(id, ctx.sender(), dim, x, y, z);
            }
            default -> { return Messages.invalidArg("mode"); }
        }
        if (!r.ok()) return Messages.fail("Restore failed: " + r.detail());
        return Messages.ok("Restored " + id + " (new entity uuid: "
            + r.newEntityUuid().map(UUID::toString).orElse("?") + ") — " + r.detail());
    }
}
