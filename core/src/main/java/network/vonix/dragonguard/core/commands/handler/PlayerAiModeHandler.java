package network.vonix.dragonguard.core.commands.handler;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.Optional;

/** Shared base for /sit, /stay, /follow — all three are essentially marker
 *  ops that produce a console-side command for the loader to push to the
 *  entity's goal-AI controller.
 *
 *  We model them as ledger AdminAction events so the loader can replay them
 *  on reload.
 */
abstract class PlayerAiModeHandler implements CommandHandler {
    protected abstract String mode();
    protected abstract String description();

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
        return Messages.ok(s.displayName() + " is now " + description() + ".");
    }
}
