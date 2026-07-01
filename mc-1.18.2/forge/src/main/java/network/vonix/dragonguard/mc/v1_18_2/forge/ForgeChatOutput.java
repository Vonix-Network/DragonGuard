package network.vonix.dragonguard.mc.v1_18_2.forge;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextComponent;
import network.vonix.dragonguard.core.commands.CommandHandler.CommandResult;

/**
 * Converts DragonGuard {@link CommandResult} into Forge 1.18.2 chat components
 * sent through {@link CommandSourceStack#sendSuccess(Component, boolean)}.
 *
 * Every message is prefixed with the gold-bold {@code [DragonGuard]} brand.
 * The {@code broadcastToAdmins} flag on {@code sendSuccess} is always false:
 * DragonGuard output is for the caller, not the admin-op-broadcast channel.
 */
public final class ForgeChatOutput {

    public static final String BRAND_TEXT = "[DragonGuard]";
    private static final Style BRAND_STYLE =
        Style.EMPTY.withColor(ChatFormatting.GOLD).withBold(true);

    private ForgeChatOutput() {}

    /** Send a CommandResult as one chat line per message. */
    public static void send(CommandSourceStack src, CommandResult result) {
        if (result == null) return;
        for (String line : result.messages()) {
            src.sendSuccess(brand(line, result.ok()), false);
        }
    }

    /** One-shot success message (used by binding-level errors). */
    public static void sendInfo(CommandSourceStack src, String msg) {
        src.sendSuccess(brand(msg, true), false);
    }

    /** One-shot failure message (binding-level pre-dispatch errors). */
    public static void sendFail(CommandSourceStack src, String msg) {
        src.sendSuccess(brand(msg, false), false);
    }

    private static MutableComponent brand(String line, boolean ok) {
        MutableComponent prefix = new TextComponent(BRAND_TEXT).setStyle(BRAND_STYLE);
        Style bodyStyle = Style.EMPTY.withColor(ok ? ChatFormatting.WHITE : ChatFormatting.RED);
        // Strip the leaky {brand} placeholder that core Messages.branded(...)
        // prepends — the loader owns the visible brand prefix, so we don't
        // want the raw token appearing in chat.
        String cleaned = line == null ? "" : line.replace("{brand} ", "").replace("{brand}", "");
        MutableComponent body = new TextComponent(" " + cleaned)
            .setStyle(bodyStyle);
        return prefix.append(body);
    }
}
