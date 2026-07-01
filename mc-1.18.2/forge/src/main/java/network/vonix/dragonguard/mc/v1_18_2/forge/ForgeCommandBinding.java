package network.vonix.dragonguard.mc.v1_18_2.forge;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import network.vonix.dragonguard.core.DragonGuardCore;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.CommandRouter;
import network.vonix.dragonguard.core.commands.CommandSpec;
import network.vonix.dragonguard.core.commands.DragonAdminTree;
import network.vonix.dragonguard.core.commands.DragonTree;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Translates the DragonGuard {@link CommandSpec} tree into Brigadier nodes
 * on a Forge 1.18.2 server.
 *
 * <p>Wiring contract (called from {@code DragonGuardForge}):</p>
 * <ol>
 *   <li>{@link #installDeferredCommandHook()} — constructor-time; reserves the
 *       static dispatcher slot used when Brigadier registers commands before
 *       the core is booted.</li>
 *   <li>{@link #bindCore(DragonGuardCore)} — on {@code ServerAboutToStartEvent}.
 *       Stores the core and, if Brigadier already fired, replays the stashed
 *       dispatcher to register the trees.</li>
 *   <li>{@link #onRegisterCommands(RegisterCommandsEvent, DragonGuardCore)} —
 *       on {@code RegisterCommandsEvent}. Registers immediately if the core
 *       is available; otherwise stashes the dispatcher for replay.</li>
 * </ol>
 *
 * <p>Permission checks are NOT duplicated on Brigadier's {@code .requires(...)}.
 * Vanilla caches op-level results at command-tree-registration time, so we
 * register every node and defer the check to {@link CommandRouter}, which
 * calls the bound {@code PermsBackend} at execution time.</p>
 */
public final class ForgeCommandBinding {

    private static final Logger LOG = LogManager.getLogger("dragonguard");

    private static final AtomicReference<DragonGuardCore> CORE = new AtomicReference<>();
    private static final AtomicReference<CommandDispatcher<CommandSourceStack>> DEFERRED =
        new AtomicReference<>();

    private ForgeCommandBinding() {}

    // ---------------------------------------------------------------------
    // Lifecycle entry points
    // ---------------------------------------------------------------------

    /**
     * Pre-reserves the deferred-dispatcher slot. Safe to call multiple times.
     * Called from {@code DragonGuardForge}'s constructor before any Forge event
     * has fired so we are guaranteed not to lose a {@link RegisterCommandsEvent}
     * that arrives before {@link #bindCore(DragonGuardCore)}.
     */
    public static void installDeferredCommandHook() {
        DEFERRED.set(null);
        CORE.set(null);
        LOG.debug("DragonGuard deferred command hook installed");
    }

    /**
     * Bind the core engine. If Brigadier already fired before the core was
     * available, the stashed dispatcher is replayed here so commands appear
     * without waiting for {@code /reload}.
     *
     * <p>When commands are registered AFTER {@code RegisterCommandsEvent} has
     * already fired (deferred replay path), the client-side command tree has
     * already been serialized and sent to every connecting player as a
     * {@code ClientboundCommandsPacket}. Late-registered nodes exist in the
     * server dispatcher (so console works) but the vanilla client silently
     * rejects them because its local Brigadier tree has no matching literal
     * — producing "no response at all" for players. We fix this by
     * re-sending the command tree to every already-connected player via
     * {@link net.minecraft.server.MinecraftServer#getCommands()}.sendCommands}.</p>
     */
    public static void bindCore(DragonGuardCore core, MinecraftServer server) {
        CORE.set(core);
        CommandDispatcher<CommandSourceStack> pending = DEFERRED.getAndSet(null);
        if (pending != null) {
            LOG.info("DragonGuard core bound after Brigadier fired — replaying stashed dispatcher");
            registerAll(pending, core);
            if (server != null) {
                int n = 0;
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    server.getCommands().sendCommands(p);
                    n++;
                }
                LOG.info("DragonGuard resent command tree to {} connected player(s) after late registration", n);
            }
        }
    }

    /**
     * @deprecated Retained for source-compatibility; prefer
     *             {@link #bindCore(DragonGuardCore, MinecraftServer)} so the
     *             late-registration client-tree refresh can run.
     */
    @Deprecated
    public static void bindCore(DragonGuardCore core) {
        bindCore(core, null);
    }

    /**
     * Forge event handler. If the core is bound, register now. Otherwise
     * stash the dispatcher so {@link #bindCore(DragonGuardCore)} can replay
     * it later.
     */
    public static void onRegisterCommands(RegisterCommandsEvent event, DragonGuardCore core) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        if (core == null) {
            DEFERRED.set(dispatcher);
            LOG.info("DragonGuard core not yet bound — Brigadier dispatcher stashed for replay");
            return;
        }
        registerAll(dispatcher, core);
    }

    // ---------------------------------------------------------------------
    // Registration
    // ---------------------------------------------------------------------

    private static void registerAll(CommandDispatcher<CommandSourceStack> dispatcher,
                                    DragonGuardCore core) {
        CommandRouter playerRouter = new CommandRouter(DragonTree.ROOT);
        CommandRouter adminRouter  = new CommandRouter(DragonAdminTree.ROOT);

        LiteralCommandNode<CommandSourceStack> playerNode = dispatcher.register(
            buildLiteral((CommandSpec.Branch) DragonTree.ROOT, playerRouter));

        LiteralCommandNode<CommandSourceStack> adminNode = dispatcher.register(
            buildLiteral((CommandSpec.Branch) DragonAdminTree.ROOT, adminRouter));

        // /dga alias for /dragonadmin.
        // NOTE: Brigadier's `.redirect(target)` on a literal does NOT forward
        // subcommands cleanly in 1.18.2 when the target has its own `.executes`
        // and children — the client tree serializer emits the alias with no
        // usable subtree, so `/dga stats` returns "Unknown or incomplete
        // command". Fix: rebuild the admin tree under the alias literal so
        // /dga has its own full copy of the subcommand nodes.
        dispatcher.register(buildLiteralNamed(
            "dga", (CommandSpec.Branch) DragonAdminTree.ROOT, adminRouter));

        LOG.info("DragonGuard registered Brigadier commands: /{} /{} /dga",
            playerNode.getLiteral(), adminNode.getLiteral());
    }

    /**
     * Same as {@link #buildLiteral} but registers the tree under an override
     * literal name (used for the {@code /dga} alias). We can't rely on
     * Brigadier {@code .redirect(...)} — see registerAll() for the rationale.
     */
    private static LiteralArgumentBuilder<CommandSourceStack> buildLiteralNamed(
            String literalName, CommandSpec.Branch branch, CommandRouter router) {
        LiteralArgumentBuilder<CommandSourceStack> root =
            LiteralArgumentBuilder.literal(literalName);
        List<String> path = new ArrayList<>();
        path.add(branch.name()); // dispatch by the CANONICAL branch name so the
                                 // router still resolves against DragonAdminTree.
        attachChildren(root, branch, path, router);
        final List<String> pathCopy = List.copyOf(path);
        root.executes(ctx -> dispatch(ctx.getSource(), pathCopy, new LinkedHashMap<>(), router));
        return root;
    }

    // ---------------------------------------------------------------------
    // Tree translation
    // ---------------------------------------------------------------------

    private static LiteralArgumentBuilder<CommandSourceStack> buildLiteral(
            CommandSpec.Branch branch, CommandRouter router) {
        LiteralArgumentBuilder<CommandSourceStack> root =
            LiteralArgumentBuilder.literal(branch.name());
        List<String> path = new ArrayList<>();
        path.add(branch.name());
        attachChildren(root, branch, path, router);
        // Bare `/dragon` / `/dragonadmin` dispatches with empty args; router
        // returns "Unknown subcommand" (or runs a help leaf if matched).
        final List<String> pathCopy = List.copyOf(path);
        root.executes(ctx -> dispatch(ctx.getSource(), pathCopy, new LinkedHashMap<>(), router));
        return root;
    }

    private static void attachChildren(ArgumentBuilder<CommandSourceStack, ?> parent,
                                       CommandSpec.Branch branch,
                                       List<String> parentPath,
                                       CommandRouter router) {
        for (CommandSpec child : branch.children()) {
            List<String> childPath = new ArrayList<>(parentPath);
            childPath.add(child.name());
            LiteralArgumentBuilder<CommandSourceStack> childLit =
                LiteralArgumentBuilder.literal(child.name());

            if (child instanceof CommandSpec.Branch sub) {
                attachChildren(childLit, sub, childPath, router);
                final List<String> pathCopy = List.copyOf(childPath);
                childLit.executes(ctx -> dispatch(ctx.getSource(), pathCopy,
                    new LinkedHashMap<>(), router));
            } else if (child instanceof CommandSpec.Leaf leaf) {
                attachLeaf(childLit, leaf, childPath, router);
            }
            parent.then(childLit);
        }
    }

    /**
     * Attach a leaf's arguments to its literal parent.
     * Literal-marker args (e.g. a STRING arg with description "literal `on`")
     * are auto-filled from the leaf's own name — they are not user-typed
     * arguments and so do not produce Brigadier nodes.
     * Remaining args are chained required → optional; every node from the
     * first-optional onwards (and the last node always) is terminal.
     */
    private static void attachLeaf(LiteralArgumentBuilder<CommandSourceStack> leafLit,
                                   CommandSpec.Leaf leaf,
                                   List<String> path,
                                   CommandRouter router) {
        final List<String> pathCopy = List.copyOf(path);

        List<CommandSpec.ArgSpec> literalMarkers = new ArrayList<>();
        List<CommandSpec.ArgSpec> realArgs = new ArrayList<>();
        for (CommandSpec.ArgSpec a : leaf.args()) {
            if (isLiteralMarker(a)) literalMarkers.add(a);
            else realArgs.add(a);
        }

        if (realArgs.isEmpty()) {
            leafLit.executes(ctx -> executeLeaf(ctx, pathCopy, leaf,
                literalMarkers, List.of(), router));
            return;
        }

        int firstOpt = realArgs.size();
        for (int i = 0; i < realArgs.size(); i++) {
            if (realArgs.get(i).optional()) { firstOpt = i; break; }
        }
        final int firstOptF = firstOpt;

        // Build each required-arg builder.
        List<RequiredArgumentBuilder<CommandSourceStack, ?>> chain = new ArrayList<>();
        for (CommandSpec.ArgSpec a : realArgs) {
            chain.add(buildArgBuilder(a));
        }

        // Terminate: deepest node always; nodes at-or-after firstOpt-1 also.
        for (int i = 0; i < chain.size(); i++) {
            final int idx = i;
            boolean terminal = (idx == chain.size() - 1) || (idx >= firstOptF - 1);
            if (terminal) {
                List<CommandSpec.ArgSpec> presentSlice = List.copyOf(realArgs.subList(0, idx + 1));
                chain.get(idx).executes(ctx -> executeLeaf(ctx, pathCopy, leaf,
                    literalMarkers, presentSlice, router));
            }
        }

        // Stitch chain[i] -> chain[i+1]
        for (int i = chain.size() - 2; i >= 0; i--) {
            chain.get(i).then(chain.get(i + 1));
        }
        leafLit.then(chain.get(0));

        // If the very first real arg is optional, the bare literal is valid.
        if (realArgs.get(0).optional()) {
            leafLit.executes(ctx -> executeLeaf(ctx, pathCopy, leaf,
                literalMarkers, List.of(), router));
        }
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ?> buildArgBuilder(
            CommandSpec.ArgSpec arg) {
        return switch (arg.type()) {
            case PLAYER       -> RequiredArgumentBuilder.argument(arg.name(), EntityArgument.player());
            case UUID         -> RequiredArgumentBuilder.argument(arg.name(), StringArgumentType.string());
            case STRING       -> RequiredArgumentBuilder.argument(arg.name(), StringArgumentType.string());
            case INT          -> RequiredArgumentBuilder.argument(arg.name(), IntegerArgumentType.integer());
            case NAME_OR_UUID -> RequiredArgumentBuilder.argument(arg.name(), StringArgumentType.string());
            case COORDS_XYZ   -> RequiredArgumentBuilder.argument(arg.name(), Vec3Argument.vec3());
            case DIMENSION    -> RequiredArgumentBuilder.argument(arg.name(), DimensionArgument.dimension());
            case PAGE         -> RequiredArgumentBuilder.argument(arg.name(), IntegerArgumentType.integer(1, 1000));
        };
    }

    // ---------------------------------------------------------------------
    // Execution
    // ---------------------------------------------------------------------

    private static int executeLeaf(CommandContext<CommandSourceStack> bctx,
                                   List<String> path,
                                   CommandSpec.Leaf leaf,
                                   List<CommandSpec.ArgSpec> literalMarkers,
                                   List<CommandSpec.ArgSpec> presentArgs,
                                   CommandRouter router) {
        Map<String, Object> args = new LinkedHashMap<>();

        // Auto-fill literal markers from the leaf's name.
        for (CommandSpec.ArgSpec lm : literalMarkers) {
            args.put(lm.name(), leaf.name());
        }

        for (CommandSpec.ArgSpec a : presentArgs) {
            try {
                Object val = pullArg(bctx, a);
                if (val != null) args.put(a.name(), val);
            } catch (CommandSyntaxException cse) {
                ForgeChatOutput.sendFail(bctx.getSource(),
                    "Bad argument '" + a.name() + "': " + cse.getMessage());
                return 0;
            } catch (IllegalArgumentException iae) {
                ForgeChatOutput.sendFail(bctx.getSource(),
                    "Bad argument '" + a.name() + "': " + iae.getMessage());
                return 0;
            }
        }

        return dispatch(bctx.getSource(), path, args, router);
    }

    private static int dispatch(CommandSourceStack src,
                                List<String> path,
                                Map<String, Object> args,
                                CommandRouter router) {
        DragonGuardCore core = CORE.get();
        if (core == null) {
            ForgeChatOutput.sendFail(src, "DragonGuard is not initialised yet.");
            return 0;
        }

        boolean isConsole = src.getEntity() == null;
        UUID sender = isConsole ? new UUID(0L, 0L) : src.getEntity().getUUID();

        CommandHandler.CommandResult result;
        try {
            result = router.dispatch(path, args, sender, isConsole, core.services());
        } catch (RuntimeException ex) {
            LOG.error("DragonGuard handler threw", ex);
            ForgeChatOutput.sendFail(src, "Internal error: " + ex.getMessage());
            return 0;
        }

        ForgeChatOutput.send(src, result);
        return result != null && result.ok() ? 1 : 0;
    }

    private static Object pullArg(CommandContext<CommandSourceStack> bctx, CommandSpec.ArgSpec a)
            throws CommandSyntaxException {
        switch (a.type()) {
            case PLAYER -> {
                ServerPlayer p = EntityArgument.getPlayer(bctx, a.name());
                return p.getUUID();
            }
            case UUID -> {
                String raw = StringArgumentType.getString(bctx, a.name());
                try { return java.util.UUID.fromString(raw); }
                catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("Not a UUID: " + raw);
                }
            }
            case STRING, NAME_OR_UUID -> {
                return StringArgumentType.getString(bctx, a.name());
            }
            case INT, PAGE -> {
                return IntegerArgumentType.getInteger(bctx, a.name());
            }
            case COORDS_XYZ -> {
                Vec3 v = Vec3Argument.getVec3(bctx, a.name());
                return new double[] { v.x, v.y, v.z };
            }
            case DIMENSION -> {
                ServerLevel lvl = DimensionArgument.getDimension(bctx, a.name());
                return lvl.dimension().location().toString();
            }
        }
        return null;
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private static boolean isLiteralMarker(CommandSpec.ArgSpec a) {
        if (a.type() != CommandSpec.ArgType.STRING) return false;
        String d = a.description();
        if (d == null) return false;
        String low = d.toLowerCase();
        return low.startsWith("literal ") || low.startsWith("literal`");
    }
}
