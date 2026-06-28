package network.vonix.dragonguard.core.tracker;

import java.util.UUID;

/**
 * Hook the loader glue invokes when an in-world taming event fires.
 *
 * <p>The implementation provided by {@link SweepTicker} upserts the dragon's current
 * snapshot with {@code status=LIVE} and appends a
 * {@link network.vonix.dragonguard.core.events.DragonEvent.Tamed} row.
 */
@FunctionalInterface
public interface TamingListener {

    /**
     * Called once per successful tame.
     *
     * @param dragonUuid entity UUID of the freshly-tamed dragon
     * @param ownerUuid  player who tamed it
     */
    void onTamed(UUID dragonUuid, UUID ownerUuid);
}
