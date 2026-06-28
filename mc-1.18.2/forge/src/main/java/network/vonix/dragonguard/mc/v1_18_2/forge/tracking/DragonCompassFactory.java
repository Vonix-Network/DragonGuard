package network.vonix.dragonguard.mc.v1_18_2.forge.tracking;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;

/**
 * Server-side factory that builds a vanilla {@link Items#COMPASS} ItemStack whose
 * client-side renderer will point at a dragon's last known coordinates.
 *
 * <p>Uses the vanilla 1.18.2 LodestoneTracker NBT layout that {@code CompassItem}
 * already reads — no client mod required:
 * <pre>
 *   LodestoneTracked     : byte   = 1
 *   LodestonePos         : compound{X:int, Y:int, Z:int}   (via NbtUtils.writeBlockPos)
 *   LodestoneDimension   : string = e.g. "minecraft:overworld"
 *   display.Name         : string = JSON-serialized "Tracker: &lt;name&gt;" in gold
 * </pre>
 *
 * The compass is purely cosmetic-with-meaning: it does NOT update when the dragon
 * moves; it points at the snapshot's recorded position at construction time.
 */
public final class DragonCompassFactory {

    private DragonCompassFactory() {}

    /**
     * Build a tracker compass for {@code snapshot}.
     *
     * @param snapshot the dragon's last known position + name + dimension
     * @param ignoredLevel currently unused — accepted for API symmetry with future
     *                     dimension-resolution use cases; pass {@code null} if you
     *                     have no Level handle.
     * @return a fresh {@link ItemStack} of {@link Items#COMPASS}, NEVER null/empty.
     */
    public static ItemStack create(DragonSnapshot snapshot, Object ignoredLevel) {
        ItemStack stack = new ItemStack(Items.COMPASS);
        CompoundTag tag = stack.getOrCreateTag();

        BlockPos pos = new BlockPos(
            (int) Math.floor(snapshot.posX()),
            (int) Math.floor(snapshot.posY()),
            (int) Math.floor(snapshot.posZ())
        );

        tag.put("LodestonePos", NbtUtils.writeBlockPos(pos));
        tag.putString("LodestoneDimension", snapshot.dimensionKey());
        tag.putBoolean("LodestoneTracked", true);

        // display.Name = JSON-serialized gold component "Tracker: <name>"
        String dragonName = snapshot.displayName() == null || snapshot.displayName().isEmpty()
            ? "Dragon"
            : snapshot.displayName();

        Component title = new TextComponent("Tracker: " + dragonName)
            .withStyle(Style.EMPTY
                .withColor(ChatFormatting.GOLD)
                .withHoverEvent(new HoverEvent(
                    HoverEvent.Action.SHOW_TEXT,
                    new TextComponent("Last seen in " + snapshot.dimensionKey()
                        + " at " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ())
                )));

        CompoundTag display = new CompoundTag();
        display.putString("Name", Component.Serializer.toJson(title));
        tag.put("display", display);

        return stack;
    }
}
