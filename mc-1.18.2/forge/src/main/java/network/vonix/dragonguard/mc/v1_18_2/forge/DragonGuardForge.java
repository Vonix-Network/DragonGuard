package network.vonix.dragonguard.mc.v1_18_2.forge;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import network.vonix.dragonguard.core.DragonGuardCore;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.concurrent.atomic.AtomicReference;

/**
 * Forge 1.18.2 mod entry. Mod id: {@code dragonguard}.
 *
 * Responsibilities, in order of server lifecycle:
 *   1. {@link ServerAboutToStartEvent} -> boot {@link DragonGuardCore} with a {@link ForgeDragonAdapter}
 *   2. {@link RegisterCommandsEvent}   -> register /dragon and /dragonadmin via {@link ForgeCommandBinding}
 *   3. {@link EntityJoinWorldEvent}    -> push to {@link ForgeEntityHooks} (tame detect + persistence force)
 *   4. {@link ServerStoppingEvent}     -> shutdown core
 *
 * Note: RegisterCommandsEvent can fire BEFORE ServerAboutToStartEvent on /reload
 * — see ForgeCommandBinding's deferred-dispatcher pattern.
 */
@Mod(DragonGuardForge.MOD_ID)
public final class DragonGuardForge {

    public static final String MOD_ID = "dragonguard";
    private static final Logger LOG = LogManager.getLogger(MOD_ID);
    private static final AtomicReference<DragonGuardCore> CORE = new AtomicReference<>();

    public DragonGuardForge() {
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(new ForgeEntityHooks(CORE::get));
        ForgeCommandBinding.installDeferredCommandHook();
        LOG.info("DragonGuard initialised (mod entry registered)");
    }

    @SubscribeEvent
    public void onServerAboutToStart(ServerAboutToStartEvent event) {
        try {
            ForgeDragonAdapter adapter = new ForgeDragonAdapter(event.getServer());
            java.nio.file.Path serverDir = event.getServer().getServerDirectory().toPath();
            net.minecraft.server.MinecraftServer server = event.getServer();
            DragonGuardCore core = DragonGuardCore.boot(
                adapter,
                serverDir,
                uuid -> {
                    // Look up op level via vanilla op list; returns 0 if not op.
                    var profile = server.getProfileCache().get(uuid).orElse(null);
                    if (profile == null) return 0;
                    var entry = server.getPlayerList().getOps().get(profile);
                    return entry == null ? 0 : entry.getLevel();
                }
            );
            CORE.set(core);
            ForgeCommandBinding.bindCore(core, server);
            LOG.info("DragonGuard core booted on ServerAboutToStart");
        } catch (Exception e) {
            LOG.error("DragonGuard FAILED to boot — server will run without dragon tracking", e);
        }
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        ForgeCommandBinding.onRegisterCommands(event, CORE.get());
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        DragonGuardCore core = CORE.getAndSet(null);
        if (core != null) {
            core.shutdown();
            LOG.info("DragonGuard shut down");
        }
    }

    /** Public accessor for sibling classes (event hooks). */
    public static DragonGuardCore coreOrNull() { return CORE.get(); }
}
