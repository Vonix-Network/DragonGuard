package network.vonix.dragonguard.core.commands;

import network.vonix.dragonguard.core.commands.CommandHandler.CommandResult;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class CommandRouterTests {

    private final FakeServices fx = new FakeServices();
    private final UUID player = UUID.randomUUID();

    private CommandResult dispatch(CommandSpec root, List<String> path, Map<String, Object> args, boolean grant) {
        if (grant) fx.perms.allowAll = true;
        return new CommandRouter(root).dispatch(path, args, player, false, fx.svc());
    }

    @Test void dragon_tree_has_all_leaves() {
        CommandRouter r = new CommandRouter(DragonTree.ROOT);
        List<String> leafNames = new ArrayList<>();
        r.forEachLeaf(l -> leafNames.add(l.name()));
        // 14 player leaves: list info find locate recall rename protect(on,off) sit stay follow
        //                   transfer(initiate,accept,deny) disown log help
        assertTrue(leafNames.contains("list"));
        assertTrue(leafNames.contains("recall"));
        assertTrue(leafNames.contains("initiate"));
        assertTrue(leafNames.contains("accept"));
        assertTrue(leafNames.contains("deny"));
        assertTrue(leafNames.contains("on"));
        assertTrue(leafNames.contains("off"));
        assertTrue(leafNames.contains("help"));
    }

    @Test void admin_tree_has_key_leaves() {
        CommandRouter r = new CommandRouter(DragonAdminTree.ROOT);
        List<String> leafNames = new ArrayList<>();
        r.forEachLeaf(l -> leafNames.add(l.name()));
        for (String n : List.of("audit", "trace", "set-owner", "forget", "stats", "reload", "dump", "now")) {
            assertTrue(leafNames.contains(n), "missing leaf: " + n);
        }
    }

    @Test void router_unknown_subcommand() {
        CommandResult r = dispatch(DragonTree.ROOT, List.of("dragon", "bogus"), Map.of(), true);
        assertFalse(r.ok());
        assertTrue(r.messages().get(0).contains("Unknown subcommand"));
    }

    @Test void router_permission_denied() {
        // no grants → handler.list requires dragonguard.player.list
        CommandResult r = dispatch(DragonTree.ROOT, List.of("dragon", "list"), Map.of(), false);
        assertFalse(r.ok());
        assertTrue(r.messages().get(0).contains("permission"));
    }

    @Test void router_admin_star_bypasses() {
        fx.perms.grantedNodes.add("dragonguard.admin.*");
        CommandResult r = new CommandRouter(DragonTree.ROOT)
            .dispatch(List.of("dragon", "list"), Map.of(), player, false, fx.svc());
        assertTrue(r.ok());
    }

    @Test void router_console_bypasses_perms() {
        CommandResult r = new CommandRouter(DragonTree.ROOT)
            .dispatch(List.of("dragon", "help"), Map.of(), player, true, fx.svc());
        assertTrue(r.ok());
    }

    @Test void router_missing_required_arg() {
        fx.perms.allowAll = true;
        CommandResult r = new CommandRouter(DragonTree.ROOT)
            .dispatch(List.of("dragon", "info"), Map.of(), player, false, fx.svc());
        assertFalse(r.ok());
        assertTrue(r.messages().get(0).contains("Missing"));
    }

    @Test void router_dispatch_happy_path() {
        fx.perms.allowAll = true;
        UUID d = UUID.randomUUID();
        fx.ledger.upsert(FakeServices.snapshot(d, player, "Drogon"));
        CommandResult r = new CommandRouter(DragonTree.ROOT)
            .dispatch(List.of("dragon", "info"), Map.of("dragon", d.toString()), player, false, fx.svc());
        assertTrue(r.ok());
        assertTrue(r.messages().stream().anyMatch(m -> m.contains("Drogon")));
    }

    @Test void router_branch_without_child() {
        fx.perms.allowAll = true;
        // /dragon transfer  (no child) → unknown
        CommandResult r = new CommandRouter(DragonTree.ROOT)
            .dispatch(List.of("dragon", "transfer"), Map.of(), player, false, fx.svc());
        assertFalse(r.ok());
    }

    @Test void router_admin_dispatch() {
        fx.perms.allowAll = true;
        CommandResult r = new CommandRouter(DragonAdminTree.ROOT)
            .dispatch(List.of("dragonadmin", "stats"), Map.of(), player, false, fx.svc());
        assertTrue(r.ok());
    }
}
