package network.vonix.dragonguard.core.commands.handler;

import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

/** /dragon help — universally available, no perm node required. */
public final class PlayerHelpHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        return Messages.ok(
            "DragonGuard player commands:",
            "  /dragon list [page]",
            "  /dragon info|find|locate <dragon>",
            "  /dragon recall <dragon> [confirm]",
            "  /dragon rename <dragon> <name>",
            "  /dragon protect <dragon> on|off",
            "  /dragon sit|stay|follow <dragon>",
            "  /dragon transfer initiate <dragon> <player>",
            "  /dragon transfer accept|deny",
            "  /dragon disown <dragon>",
            "  /dragon log <dragon>",
            "  /dragon help"
        );
    }
}
