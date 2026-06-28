package network.vonix.dragonguard.core.commands;

import java.util.List;

/**
 * Recursive plain-Java description of the command tree.
 * The loader translates these to Brigadier; core never imports Brigadier.
 *
 * Contract source: SHARED-CONTRACTS.md §5 (frozen, quoted verbatim).
 */
public sealed interface CommandSpec {
    String name();
    String permission();
    String description();

    record Leaf(
        String name,
        String permission,
        String description,
        List<ArgSpec> args,
        Class<? extends CommandHandler> handlerClass
    ) implements CommandSpec {}

    record Branch(
        String name,
        String permission,
        String description,
        List<CommandSpec> children
    ) implements CommandSpec {}

    record ArgSpec(String name, ArgType type, boolean optional, String description) {}
    enum ArgType { PLAYER, UUID, STRING, INT, NAME_OR_UUID, COORDS_XYZ, DIMENSION, PAGE }
}
