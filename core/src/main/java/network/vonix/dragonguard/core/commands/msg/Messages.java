package network.vonix.dragonguard.core.commands.msg;

import network.vonix.dragonguard.core.commands.CommandHandler.CommandResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Templated message factory.
 *
 * The brand prefix `[DragonGuard]` is emitted as the literal token
 * `{brand}`; the loader is expected to substitute it with the configured
 * gold-bold tag from {@code config.brand}. Coordinate / name placeholders
 * (`{playerName}`, `{dragonName}`, `{dim}`, `{x}`, `{y}`, `{z}`, ...) MAY be
 * pre-substituted by core when the values are known.
 */
public final class Messages {

    public static final String BRAND = "{brand}";

    private Messages() {}

    /** Substitute `{k}` placeholders in {@code template} from the given map. */
    public static String fmt(String template, Map<String, ?> vars) {
        String out = template;
        for (var e : vars.entrySet()) {
            out = out.replace("{" + e.getKey() + "}",
                              e.getValue() == null ? "" : e.getValue().toString());
        }
        return out;
    }

    public static String fmt(String template, String k1, Object v1) {
        return template.replace("{" + k1 + "}", v1 == null ? "" : v1.toString());
    }

    /** Brand-prefix every line. */
    public static List<String> branded(String... lines) {
        List<String> out = new ArrayList<>(lines.length);
        for (String line : lines) out.add(BRAND + " " + line);
        return out;
    }

    public static CommandResult ok(String... lines) {
        return CommandResult.okList(branded(lines));
    }

    public static CommandResult fail(String line) {
        return CommandResult.fail(BRAND + " " + line);
    }

    // ── canonical strings ────────────────────────────────────────────────

    public static CommandResult noPermission() {
        return fail("You do not have permission to use this command.");
    }

    public static CommandResult consoleOnly() {
        return fail("This command can only be run from console.");
    }

    public static CommandResult playerOnly() {
        return fail("This command must be run by an in-game player.");
    }

    public static CommandResult missingArg(String name) {
        return fail("Missing required argument: " + name);
    }

    public static CommandResult invalidArg(String name) {
        return fail("Invalid argument: " + name);
    }

    public static CommandResult dragonNotFound(String token) {
        return fail("No dragon found matching: " + token);
    }

    public static CommandResult playerNotFound(String token) {
        return fail("No player found matching: " + token);
    }

    public static CommandResult notOwner() {
        return fail("You do not own that dragon.");
    }
}
