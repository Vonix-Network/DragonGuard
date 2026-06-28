package network.vonix.dragonguard.mc.v1_18_2.forge;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;
import network.vonix.dragonguard.core.DragonGuardCore;
import network.vonix.dragonguard.core.api.LedgerStore;
import network.vonix.dragonguard.core.events.DragonEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Forge event hooks for DragonGuard.
 *
 * <p>Responsibilities:
 * <ul>
 *   <li>{@link EntityJoinWorldEvent} — detect dragons entering the world.
 *       If {@code persistence.enforce-on-load} is true, pins
 *       {@code PersistenceRequired}. Also detects ownership transitions vs.
 *       the in-memory last-known owner map and routes them to
 *       {@link network.vonix.dragonguard.core.tracker.TamingListener#onTamed}.</li>
 *   <li>{@link LivingDeathEvent} — marks the ledger {@code DEAD} and appends a
 *       {@link DragonEvent.Died} record.</li>
 * </ul>
 *
 * <p>Core lookup is lazy via the {@link Supplier} so the hooks can be
 * registered with the event bus before the core has finished booting
 * ({@code ServerAboutToStartEvent} fires after construction).
 */
public final class ForgeEntityHooks {

    private static final Logger LOG = LoggerFactory.getLogger("network.vonix.dragonguard.forge.hooks");

    private final Supplier<DragonGuardCore> coreSupplier;

    /**
     * Last-known owner per dragon entity UUID. {@code null} marker is stored as
     * {@link #NO_OWNER} because ConcurrentHashMap forbids null values.
     */
    private final Map<UUID, UUID> lastOwner = new ConcurrentHashMap<>();

    private static final UUID NO_OWNER = new UUID(0L, 0L);

    public ForgeEntityHooks(Supplier<DragonGuardCore> coreSupplier) {
        this.coreSupplier = coreSupplier;
        // NOTE: DragonGuardForge already registers this instance with
        // MinecraftForge.EVENT_BUS; we intentionally do not self-register here
        // to avoid double-dispatching every event.
    }

    // ------------------------------------------------------------------ events

    @SubscribeEvent
    public void onEntityJoin(EntityJoinWorldEvent event) {
        if (event.getWorld().isClientSide) return;
        Entity raw = event.getEntity();
        if (!(raw instanceof Mob mob)) return;

        DragonGuardCore core = coreSupplier.get();
        if (core == null) return; // pre-boot

        if (!core.adapter().isDragonEntityType(typeKey(mob))) {
            // Try class-level detection too: if the adapter is our impl it will
            // already classify by class; but isDragonEntityType is key-only. We
            // still want to track class-hierarchy dragons whose type key looks
            // generic. Fall back via reflection-safe instanceof check by asking
            // the detector via the live adapter when available.
            if (!(core.adapter() instanceof ForgeDragonAdapter fda) || !fda.detector().isDragon(mob)) {
                return;
            }
        }

        UUID dragonUuid = mob.getUUID();

        // 1) PersistenceRequired enforcement
        try {
            if (core.config().persistence().enforceOnLoad() && !mob.isPersistenceRequired()) {
                mob.setPersistenceRequired();
                core.ledger().appendEvent(new DragonEvent.PersistenceForced(
                        dragonUuid, System.currentTimeMillis(), true));
            }
        } catch (Throwable t) {
            LOG.warn("enforce-on-load failed for {}: {}", dragonUuid, t.toString());
        }

        // 2) Tame-transition detection
        try {
            UUID currentOwner = (mob instanceof TamableAnimal tame) ? tame.getOwnerUUID() : null;
            UUID prev = lastOwner.get(dragonUuid);
            // prev == null  -> never seen; record without firing
            // prev == NO_OWNER and currentOwner != null -> taming transition
            // prev != NO_OWNER and currentOwner != prev (still non-null)
            //      -> ownership transfer; emit onTamed for the new owner
            UUID prevReal = (prev == NO_OWNER) ? null : prev;
            if (prev != null && currentOwner != null && !currentOwner.equals(prevReal)) {
                core.tracker().onTamed(dragonUuid, currentOwner);
            }
            lastOwner.put(dragonUuid, currentOwner == null ? NO_OWNER : currentOwner);
        } catch (Throwable t) {
            LOG.warn("tame-transition check failed for {}: {}", dragonUuid, t.toString());
        }
    }

    @SubscribeEvent
    public void onLivingDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntityLiving();
        if (entity == null || entity.level.isClientSide) return;
        if (!(entity instanceof Mob mob)) return;

        DragonGuardCore core = coreSupplier.get();
        if (core == null) return;

        String typeKey = typeKey(mob);
        boolean isDragon = core.adapter().isDragonEntityType(typeKey)
                || (core.adapter() instanceof ForgeDragonAdapter fda && fda.detector().isDragon(mob));
        if (!isDragon) return;

        UUID dragonUuid = mob.getUUID();
        DamageSource src = event.getSource();
        String cause = src != null ? src.msgId : "unknown";
        UUID killer = null;
        if (src != null && src.getEntity() != null) {
            killer = src.getEntity().getUUID();
        }

        try {
            core.ledger().setStatus(dragonUuid, LedgerStore.Status.DEAD);
        } catch (Throwable t) {
            LOG.warn("ledger.setStatus(DEAD) failed for {}: {}", dragonUuid, t.toString());
        }
        try {
            core.ledger().appendEvent(new DragonEvent.Died(
                    dragonUuid, System.currentTimeMillis(), cause, killer));
        } catch (Throwable t) {
            LOG.warn("ledger.appendEvent(Died) failed for {}: {}", dragonUuid, t.toString());
        }
        lastOwner.remove(dragonUuid);
    }

    // ------------------------------------------------------------------ helpers

    private static String typeKey(Mob mob) {
        ResourceLocation rl = ForgeRegistries.ENTITIES.getKey(mob.getType());
        return rl != null ? rl.toString() : "<unknown>";
    }
}
