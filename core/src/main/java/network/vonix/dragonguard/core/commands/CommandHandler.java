package network.vonix.dragonguard.core.commands;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Contract source: SHARED-CONTRACTS.md §5.
 *
 * Handlers are pure functions of (sender, args, services) -> CommandResult.
 * No MC types may leak in; the loader resolves player names / locations BEFORE
 * invoking, and substitutes the templated placeholders (`{playerName}`, etc.)
 * AFTER if it wants, or trusts the core to have pre-substituted them.
 */
public interface CommandHandler {
    CommandResult execute(CommandContext ctx);

    record CommandContext(
        UUID sender,
        boolean isConsole,
        Map<String, Object> args,
        CommandServices services
    ) {
        public Object arg(String key) { return args.get(key); }
        public String stringArg(String key) {
            Object v = args.get(key);
            return v == null ? null : v.toString();
        }
        public Integer intArg(String key) {
            Object v = args.get(key);
            if (v == null) return null;
            if (v instanceof Integer i) return i;
            try { return Integer.parseInt(v.toString()); } catch (NumberFormatException e) { return null; }
        }
        public UUID uuidArg(String key) {
            Object v = args.get(key);
            if (v == null) return null;
            if (v instanceof UUID u) return u;
            try { return UUID.fromString(v.toString()); } catch (IllegalArgumentException e) { return null; }
        }
    }

    record CommandServices(
        network.vonix.dragonguard.core.api.LedgerStore ledger,
        network.vonix.dragonguard.core.api.DragonAdapter adapter,
        network.vonix.dragonguard.core.api.PermsBackend perms,
        RestoreFacade restore
    ) {
        public CommandServices(
            network.vonix.dragonguard.core.api.LedgerStore ledger,
            network.vonix.dragonguard.core.api.DragonAdapter adapter,
            network.vonix.dragonguard.core.api.PermsBackend perms
        ) { this(ledger, adapter, perms, null); }
    }

    record CommandResult(boolean ok, List<String> messages) {
        public static CommandResult ok(String... msgs)   { return new CommandResult(true,  List.of(msgs)); }
        public static CommandResult fail(String msg)     { return new CommandResult(false, List.of(msg)); }
        public static CommandResult okList(List<String> msgs) { return new CommandResult(true, List.copyOf(msgs)); }
    }
}
