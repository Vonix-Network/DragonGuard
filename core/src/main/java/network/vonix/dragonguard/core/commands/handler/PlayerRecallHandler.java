package network.vonix.dragonguard.core.commands.handler;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.Optional;

/**
 * /dragon recall <name|uuid> [confirm]  —  dragonguard.player.recall
 * Cross-dim variant gated by dragonguard.player.recall.crossdim.
 *
 * Core just validates ownership + asks adapter to teleport; cooldown
 * enforcement lives in subagent C/D and the loader (the handler reports
 * the failure as-is).
 */
public final class PlayerRecallHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        if (ctx.isConsole()) return Messages.playerOnly();
        String token = ctx.stringArg("dragon");
        if (token == null || token.isBlank()) return Messages.missingArg("dragon");
        boolean confirm = Boolean.TRUE.equals(ctx.arg("confirm"))
            || "confirm".equalsIgnoreCase(ctx.stringArg("confirm"));

        Optional<DragonSnapshot> snap = HandlerSupport.resolveDragon(ctx, token);
        if (snap.isEmpty()) return Messages.dragonNotFound(token);
        DragonSnapshot s = snap.get();
        if (!HandlerSupport.isOwnerOrBypass(ctx, s)) return Messages.notOwner();

        // Stale snapshot warn-only; the user can confirm to proceed.
        long ageMs = System.currentTimeMillis() - s.snapshotEpochMs();
        if (ageMs > 24L * 3600_000 && !confirm) {
            return Messages.fail("Snapshot is " + (ageMs / 3600_000)
                + "h old. Re-run with `confirm` to recall anyway.");
        }

        boolean ok = ctx.services().adapter().teleportTo(s.entityUuid(), ctx.sender());
        if (!ok) {
            return Messages.fail("Recall failed — dragon is not loaded. Try /dragon find first.");
        }
        return Messages.ok(s.displayName() + " has been recalled to you.");
    }
}
