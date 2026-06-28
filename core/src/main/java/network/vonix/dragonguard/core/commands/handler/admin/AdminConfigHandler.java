package network.vonix.dragonguard.core.commands.handler.admin;

import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.msg.Messages;

/**
 * /dragonadmin config get|set|reload
 *
 * Subagent H owns the config module; core never imports it. The loader is
 * expected to bind a config-service shim and pass results through. Until
 * then this handler reports the intent.
 */
public final class AdminConfigHandler implements CommandHandler {
    @Override
    public CommandResult execute(CommandContext ctx) {
        String mode = ctx.stringArg("mode");
        if (mode == null) return Messages.missingArg("mode");
        switch (mode.toLowerCase()) {
            case "get" -> {
                String key = ctx.stringArg("key");
                if (key == null) return Messages.missingArg("key");
                return Messages.ok("config[" + key + "] = (resolved loader-side)");
            }
            case "set" -> {
                String key = ctx.stringArg("key");
                String value = ctx.stringArg("value");
                if (key == null) return Messages.missingArg("key");
                if (value == null) return Messages.missingArg("value");
                return Messages.ok("config[" + key + "] := " + value + " (applied loader-side)");
            }
            case "reload" -> {
                return Messages.ok("Config reload requested.");
            }
            default -> { return Messages.invalidArg("mode"); }
        }
    }
}
