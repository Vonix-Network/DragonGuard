package network.vonix.dragonguard.core.commands;

import network.vonix.dragonguard.core.commands.msg.Messages;

import java.lang.reflect.InvocationTargetException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Walks a CommandSpec tree and dispatches to a CommandHandler instance for
 * the matched leaf. Brigadier wiring (suggestions, arg parsing) is done in
 * the loader; this router operates on already-tokenised input plus
 * resolved arg map, suitable both for direct invocation by the loader
 * AND for the unit-test harness in this package.
 *
 * Handler instances are constructed via no-arg constructor; tests can
 * supply a custom factory for handlers that need stateful collaborators.
 */
public final class CommandRouter {

    private final CommandSpec root;
    private final HandlerFactory factory;

    public CommandRouter(CommandSpec root) {
        this(root, DEFAULT_FACTORY);
    }

    public CommandRouter(CommandSpec root, HandlerFactory factory) {
        this.root = root;
        this.factory = factory;
    }

    public CommandSpec root() { return root; }

    public CommandHandler.CommandResult dispatch(List<String> path,
                                                 Map<String, Object> args,
                                                 UUID sender,
                                                 boolean isConsole,
                                                 CommandHandler.CommandServices services) {
        Match m = match(root, path, 0);
        if (m == null || !(m.spec instanceof CommandSpec.Leaf leaf)) {
            return Messages.fail("Unknown subcommand: " + String.join(" ", path));
        }

        // perm check (console bypass)
        if (!isConsole && leaf.permission() != null && !leaf.permission().isBlank()) {
            if (!services.perms().hasPermission(sender, leaf.permission())
                && !services.perms().hasPermission(sender, "dragonguard.admin.*")) {
                return Messages.noPermission();
            }
        }

        // required arg presence (loader may already have validated, but we
        // belt-and-brace here so unit tests fail loudly)
        for (CommandSpec.ArgSpec a : leaf.args()) {
            if (!a.optional() && !args.containsKey(a.name())) {
                return Messages.missingArg(a.name());
            }
        }

        CommandHandler handler;
        try {
            handler = factory.create(leaf.handlerClass());
        } catch (Exception e) {
            return Messages.fail("Failed to instantiate handler: " + leaf.handlerClass().getSimpleName());
        }
        return handler.execute(new CommandHandler.CommandContext(
            sender, isConsole, Map.copyOf(args), services));
    }

    private record Match(CommandSpec spec, int depth) {}

    private Match match(CommandSpec node, List<String> path, int depth) {
        if (depth >= path.size()) return new Match(node, depth);
        if (!node.name().equalsIgnoreCase(path.get(depth)) && depth > 0) return null;
        if (node instanceof CommandSpec.Branch b) {
            String next = depth + 1 < path.size() ? path.get(depth + 1) : null;
            if (next == null) return new Match(b, depth);
            for (CommandSpec child : b.children()) {
                if (child.name().equalsIgnoreCase(next)) {
                    Match m = match(child, path, depth + 1);
                    if (m != null) return m;
                }
            }
            return null;
        }
        return new Match(node, depth);
    }

    @FunctionalInterface
    public interface HandlerFactory {
        CommandHandler create(Class<? extends CommandHandler> cls) throws Exception;
    }

    public static final HandlerFactory DEFAULT_FACTORY = cls -> {
        try { return cls.getDeclaredConstructor().newInstance(); }
        catch (InvocationTargetException ite) {
            Throwable cause = ite.getCause();
            if (cause instanceof Exception e) throw e;
            throw ite;
        }
    };

    /** Walk the tree (DFS) — useful for help generation and tests. */
    public void forEachLeaf(java.util.function.Consumer<CommandSpec.Leaf> cb) {
        walk(root, cb);
    }
    private static void walk(CommandSpec n, java.util.function.Consumer<CommandSpec.Leaf> cb) {
        if (n instanceof CommandSpec.Leaf l) cb.accept(l);
        else if (n instanceof CommandSpec.Branch b) for (CommandSpec c : b.children()) walk(c, cb);
    }

    /** Convenience: dispatch with empty arg map. */
    public CommandHandler.CommandResult dispatch(List<String> path, UUID sender, boolean isConsole,
                                                 CommandHandler.CommandServices services) {
        return dispatch(path, new HashMap<>(), sender, isConsole, services);
    }
}
