package network.vonix.dragonguard.mc.v1_18_2.forge.tracking;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;

/**
 * Hands a {@link DragonCompassFactory} compass to a player.
 *
 * <p>Tries to insert into the player's inventory first; if full, drops at the
 * player's feet as an {@link ItemEntity} so the player never loses the tracker.
 */
public final class DragonCompassGiver {

    private DragonCompassGiver() {}

    /**
     * Give a tracker compass for {@code dragon} to {@code player}.
     *
     * @return {@code true} if the stack ended up in the player's inventory OR
     *         was successfully dropped in-world; {@code false} only on null args
     *         or a level-less player.
     */
    public static boolean give(ServerPlayer player, DragonSnapshot dragon) {
        if (player == null || dragon == null) return false;

        ItemStack stack = DragonCompassFactory.create(dragon, player.getLevel());
        if (stack.isEmpty()) return false;

        boolean added = player.getInventory().add(stack);
        if (added && stack.isEmpty()) {
            // fully absorbed by inventory
            return true;
        }

        // inventory full (or only partial absorb) — drop remainder at feet
        if (player.getLevel() == null) return false;
        ItemEntity drop = new ItemEntity(
            player.getLevel(),
            player.getX(),
            player.getY(),
            player.getZ(),
            stack.copy()
        );
        drop.setPickUpDelay(0);
        return player.getLevel().addFreshEntity(drop);
    }
}
