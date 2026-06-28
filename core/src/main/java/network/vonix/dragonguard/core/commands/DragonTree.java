package network.vonix.dragonguard.core.commands;

import network.vonix.dragonguard.core.commands.CommandSpec.ArgSpec;
import network.vonix.dragonguard.core.commands.CommandSpec.ArgType;
import network.vonix.dragonguard.core.commands.CommandSpec.Branch;
import network.vonix.dragonguard.core.commands.CommandSpec.Leaf;
import network.vonix.dragonguard.core.commands.handler.*;

import java.util.List;

/**
 * The /dragon player command tree (subagent F authoritative).
 * Permission strings are quoted verbatim from SHARED-CONTRACTS.md §4.
 */
public final class DragonTree {
    private DragonTree() {}

    public static final CommandSpec ROOT = build();

    private static CommandSpec build() {
        Leaf list = new Leaf(
            "list", "dragonguard.player.list",
            "List your tracked dragons",
            List.of(new ArgSpec("page", ArgType.PAGE, true, "1-based page number")),
            PlayerListHandler.class);

        Leaf info = new Leaf(
            "info", "dragonguard.player.info",
            "Show stored info for a dragon",
            List.of(new ArgSpec("dragon", ArgType.NAME_OR_UUID, false, "Dragon name or UUID")),
            PlayerInfoHandler.class);

        Leaf find = new Leaf(
            "find", "dragonguard.player.find",
            "Report a dragon's last known coordinates",
            List.of(new ArgSpec("dragon", ArgType.NAME_OR_UUID, false, "Dragon name or UUID")),
            PlayerFindHandler.class);

        Leaf locate = new Leaf(
            "locate", "dragonguard.player.locate",
            "Point your compass at a dragon",
            List.of(new ArgSpec("dragon", ArgType.NAME_OR_UUID, false, "Dragon name or UUID")),
            PlayerLocateHandler.class);

        Leaf recall = new Leaf(
            "recall", "dragonguard.player.recall",
            "Teleport a dragon to you",
            List.of(
                new ArgSpec("dragon",  ArgType.NAME_OR_UUID, false, "Dragon name or UUID"),
                new ArgSpec("confirm", ArgType.STRING,       true,  "literal `confirm` to override stale-snapshot guard")),
            PlayerRecallHandler.class);

        Leaf rename = new Leaf(
            "rename", "dragonguard.player.rename",
            "Rename one of your dragons",
            List.of(
                new ArgSpec("dragon", ArgType.NAME_OR_UUID, false, "Dragon name or UUID"),
                new ArgSpec("name",   ArgType.STRING,       false, "New display name")),
            PlayerRenameHandler.class);

        Branch protect = new Branch(
            "protect", "dragonguard.player.protect",
            "Toggle vanilla-despawn protection",
            List.of(
                new Leaf("on",  "dragonguard.player.protect", "Force PersistenceRequired=true",
                    List.of(new ArgSpec("dragon", ArgType.NAME_OR_UUID, false, "Dragon"),
                            new ArgSpec("mode",   ArgType.STRING,        false, "Literal `on`")),
                    PlayerProtectHandler.class),
                new Leaf("off", "dragonguard.player.protect", "Clear PersistenceRequired",
                    List.of(new ArgSpec("dragon", ArgType.NAME_OR_UUID, false, "Dragon"),
                            new ArgSpec("mode",   ArgType.STRING,        false, "Literal `off`")),
                    PlayerProtectHandler.class)
            ));

        Leaf sit = new Leaf(
            "sit", "dragonguard.player.sit",
            "Make your dragon sit",
            List.of(new ArgSpec("dragon", ArgType.NAME_OR_UUID, false, "Dragon")),
            PlayerSitHandler.class);

        Leaf stay = new Leaf(
            "stay", "dragonguard.player.sit",
            "Make your dragon stay put",
            List.of(new ArgSpec("dragon", ArgType.NAME_OR_UUID, false, "Dragon")),
            PlayerStayHandler.class);

        Leaf follow = new Leaf(
            "follow", "dragonguard.player.follow",
            "Make your dragon follow you",
            List.of(new ArgSpec("dragon", ArgType.NAME_OR_UUID, false, "Dragon")),
            PlayerFollowHandler.class);

        Branch transfer = new Branch(
            "transfer", "dragonguard.player.transfer",
            "Transfer ownership between players",
            List.of(
                new Leaf("initiate", "dragonguard.player.transfer",
                    "Offer one of your dragons to another player",
                    List.of(
                        new ArgSpec("dragon", ArgType.NAME_OR_UUID, false, "Dragon"),
                        new ArgSpec("target", ArgType.PLAYER,       false, "Receiving player")),
                    PlayerTransferInitiateHandler.class),
                new Leaf("accept", "dragonguard.player.transfer",
                    "Accept a pending transfer", List.of(),
                    PlayerTransferAcceptHandler.class),
                new Leaf("deny",   "dragonguard.player.transfer",
                    "Deny a pending transfer", List.of(),
                    PlayerTransferDenyHandler.class)
            ));

        Leaf disown = new Leaf(
            "disown", "dragonguard.player.disown",
            "Release ownership of one of your dragons",
            List.of(new ArgSpec("dragon", ArgType.NAME_OR_UUID, false, "Dragon")),
            PlayerDisownHandler.class);

        Leaf log = new Leaf(
            "log", "dragonguard.player.log",
            "Show recent events for one of your dragons",
            List.of(new ArgSpec("dragon", ArgType.NAME_OR_UUID, false, "Dragon")),
            PlayerLogHandler.class);

        Leaf help = new Leaf(
            "help", "",
            "Show DragonGuard player commands",
            List.of(),
            PlayerHelpHandler.class);

        return new Branch(
            "dragon", "dragonguard.player.*",
            "DragonGuard player command",
            List.of(list, info, find, locate, recall, rename, protect,
                    sit, stay, follow, transfer, disown, log, help));
    }
}
