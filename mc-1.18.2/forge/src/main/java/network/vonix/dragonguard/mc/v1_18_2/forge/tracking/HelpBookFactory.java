package network.vonix.dragonguard.mc.v1_18_2.forge.tracking;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Server-side factory for the DragonGuard help book.
 *
 * <p>Produces a vanilla {@link Items#WRITTEN_BOOK} ItemStack that the player
 * can right-click to read. No client mod required: vanilla renders the pages
 * as JSON {@link Component}s, honouring our {@link ClickEvent.Action#SUGGEST_COMMAND}
 * hooks so tapping a command pre-fills the chat input.
 *
 * <p>NBT shape (per 1.18.2 {@link net.minecraft.world.item.WrittenBookItem}):
 * <pre>
 *   title       : string  ("DragonGuard Help")
 *   author      : string  ("DragonGuard")
 *   generation  : int     (0 = original)
 *   resolved    : byte    (1)
 *   pages       : list of string — each entry is JSON-serialized Component
 * </pre>
 */
public final class HelpBookFactory {

    public static final String TITLE   = "DragonGuard Help";
    public static final String AUTHOR  = "DragonGuard";
    public static final String VERSION = "0.1.0-wave3";
    public static final String GITHUB_URL = "https://github.com/vonix-net/dragonguard";

    private HelpBookFactory() {}

    /** Build the help book ItemStack. */
    public static ItemStack create() {
        ItemStack stack = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = stack.getOrCreateTag();

        tag.putString("title", TITLE);
        tag.putString("author", AUTHOR);
        tag.putInt("generation", 0);
        tag.putBoolean("resolved", true);

        ListTag pages = new ListTag();
        pages.add(StringTag.valueOf(Component.Serializer.toJson(buildPage1Cover())));
        pages.add(StringTag.valueOf(Component.Serializer.toJson(buildPage2Discovery())));
        pages.add(StringTag.valueOf(Component.Serializer.toJson(buildPage3Movement())));
        pages.add(StringTag.valueOf(Component.Serializer.toJson(buildPage4Manage())));
        pages.add(StringTag.valueOf(Component.Serializer.toJson(buildPage5Admin())));
        pages.add(StringTag.valueOf(Component.Serializer.toJson(buildPage6Credits())));
        tag.put("pages", pages);

        return stack;
    }

    // ---------- pages ----------

    private static MutableComponent buildPage1Cover() {
        MutableComponent root = new TextComponent("");
        root.append(new TextComponent("DragonGuard\n")
            .withStyle(Style.EMPTY.withColor(ChatFormatting.DARK_RED).withBold(true)));
        root.append(new TextComponent("Server-side dragon tracker & rescue\n\n")
            .withStyle(ChatFormatting.DARK_GRAY));
        root.append(new TextComponent("This book is your field manual.\n\n")
            .withStyle(ChatFormatting.BLACK));
        root.append(new TextComponent("Pages 2-4: player commands.\n")
            .withStyle(ChatFormatting.BLACK));
        root.append(new TextComponent("Page 5: admin & docs link.\n")
            .withStyle(ChatFormatting.BLACK));
        root.append(new TextComponent("Page 6: credits & version.\n\n")
            .withStyle(ChatFormatting.BLACK));
        root.append(new TextComponent("Tap any command in blue to suggest it in chat.")
            .withStyle(ChatFormatting.DARK_GRAY));
        return root;
    }

    private static MutableComponent buildPage2Discovery() {
        MutableComponent root = header("Finding your dragons");
        root.append(cmdLine("/dragon list", "Show your dragons."));
        root.append(cmdLine("/dragon info <name>", "Health, owner, last seen."));
        root.append(cmdLine("/dragon find <name>", "Get a tracker compass."));
        root.append(plain("\nThe compass points to where the\n"));
        root.append(plain("dragon was last seen — it does not\n"));
        root.append(plain("update live.\n"));
        return root;
    }

    private static MutableComponent buildPage3Movement() {
        MutableComponent root = header("Bringing dragons home");
        root.append(cmdLine("/dragon recall <name>", "Teleport dragon to you."));
        root.append(cmdLine("/dragon sit <name>", "Toggle sit/stand."));
        root.append(cmdLine("/dragon follow <name>", "Toggle follow mode."));
        root.append(plain("\nRecall has a cooldown configured\n"));
        root.append(plain("by the server admins.\n"));
        return root;
    }

    private static MutableComponent buildPage4Manage() {
        MutableComponent root = header("Managing your dragons");
        root.append(cmdLine("/dragon rename <name> <new>", "Rename a dragon."));
        root.append(cmdLine("/dragon transfer <name> <p>", "Give to another player."));
        root.append(cmdLine("/dragon log <name>", "Show audit history."));
        root.append(cmdLine("/dragon help", "Re-open this book."));
        return root;
    }

    private static MutableComponent buildPage5Admin() {
        MutableComponent root = header("Admin & docs");
        root.append(cmdLine("/dragonadmin", "Op-only console."));
        root.append(plain("\nIncludes: force-restore, prune,\n"));
        root.append(plain("backup, scan, config reload.\n\n"));
        root.append(plain("Full documentation:\n").withStyle(ChatFormatting.BLACK));
        MutableComponent link = new TextComponent(GITHUB_URL)
            .withStyle(Style.EMPTY
                .withColor(ChatFormatting.BLUE)
                .withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, GITHUB_URL))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                    new TextComponent("Open in browser"))));
        root.append(link);
        return root;
    }

    private static MutableComponent buildPage6Credits() {
        MutableComponent root = header("Credits");
        root.append(plain("DragonGuard is a server-side\n"));
        root.append(plain("Forge mod for 1.18.2 to recover\n"));
        root.append(plain("tamed dragons across crashes,\n"));
        root.append(plain("chunk unloads, and griefing.\n\n"));
        root.append(new TextComponent("Version: " + VERSION + "\n")
            .withStyle(ChatFormatting.DARK_GRAY));
        root.append(new TextComponent("By the Vonix server team.\n")
            .withStyle(ChatFormatting.DARK_GRAY));
        root.append(new TextComponent("MIT licensed.")
            .withStyle(ChatFormatting.DARK_GRAY));
        return root;
    }

    // ---------- helpers ----------

    private static MutableComponent header(String title) {
        MutableComponent c = new TextComponent("");
        c.append(new TextComponent(title + "\n")
            .withStyle(Style.EMPTY.withColor(ChatFormatting.DARK_RED).withBold(true)));
        c.append(new TextComponent("\n").withStyle(ChatFormatting.BLACK));
        return c;
    }

    private static MutableComponent plain(String s) {
        return new TextComponent(s).withStyle(ChatFormatting.BLACK);
    }

    /** A clickable command line: blue command + dark-gray description + newline. */
    private static MutableComponent cmdLine(String command, String description) {
        MutableComponent line = new TextComponent("");
        line.append(new TextComponent(command)
            .withStyle(Style.EMPTY
                .withColor(ChatFormatting.BLUE)
                .withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                    new TextComponent("Click to type: " + command)))));
        line.append(new TextComponent("\n  " + description + "\n")
            .withStyle(ChatFormatting.DARK_GRAY));
        return line;
    }
}
