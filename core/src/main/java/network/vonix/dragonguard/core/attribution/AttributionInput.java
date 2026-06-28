package network.vonix.dragonguard.core.attribution;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Pure-Java input bundle the loader glue populates by reflecting/inspecting a live
 * entity. Core attribution logic operates on this record only — no Minecraft imports.
 *
 * Each {@link Optional} field corresponds to one rung of the universal attribution
 * chain (see {@link AttributionResolver}). When a rung doesn't apply, the field is
 * {@link Optional#empty()}.
 *
 * @param entityUuid           uuid of the entity being attributed (never null)
 * @param entityTypeKey        registry key, e.g. "isleofberk:night_fury" (never null)
 * @param ridingPlayerUuid     uuid of the player currently riding/controlling the entity
 * @param ownerUuidFromTamable owner uuid via vanilla TamableAnimal.getOwnerUUID()
 * @param ownableEntityOwnerUuid owner uuid via 1.20.2+ OwnableEntity.getOwnerUUID()
 * @param projectileOwnerUuid  uuid of a projectile's shooter (used to recurse)
 * @param recentDamagerUuid    last player who damaged this entity inside the damage window
 * @param nbtOwnerCandidates   well-known NBT keys → owner uuid (e.g. "OwnerUUID",
 *                             "deployerUUID", "ownerUUID"); inspection order is
 *                             insertion order
 */
public record AttributionInput(
        UUID entityUuid,
        String entityTypeKey,
        Optional<UUID> ridingPlayerUuid,
        Optional<UUID> ownerUuidFromTamable,
        Optional<UUID> ownableEntityOwnerUuid,
        Optional<UUID> projectileOwnerUuid,
        Optional<UUID> recentDamagerUuid,
        Map<String, UUID> nbtOwnerCandidates
) {
    /** Well-known NBT keys, in inspection priority order. */
    public static final java.util.List<String> WELL_KNOWN_NBT_KEYS =
            java.util.List.of("OwnerUUID", "deployerUUID", "ownerUUID", "Owner", "summoner");

    public AttributionInput {
        if (entityUuid == null) throw new NullPointerException("entityUuid");
        if (entityTypeKey == null) throw new NullPointerException("entityTypeKey");
        ridingPlayerUuid       = ridingPlayerUuid       == null ? Optional.empty() : ridingPlayerUuid;
        ownerUuidFromTamable   = ownerUuidFromTamable   == null ? Optional.empty() : ownerUuidFromTamable;
        ownableEntityOwnerUuid = ownableEntityOwnerUuid == null ? Optional.empty() : ownableEntityOwnerUuid;
        projectileOwnerUuid    = projectileOwnerUuid    == null ? Optional.empty() : projectileOwnerUuid;
        recentDamagerUuid      = recentDamagerUuid      == null ? Optional.empty() : recentDamagerUuid;
        nbtOwnerCandidates     = nbtOwnerCandidates     == null ? Map.of() : Map.copyOf(nbtOwnerCandidates);
    }

    /** Convenience builder for tests / loader glue. */
    public static Builder builder(UUID entityUuid, String entityTypeKey) {
        return new Builder(entityUuid, entityTypeKey);
    }

    public static final class Builder {
        private final UUID entityUuid;
        private final String entityTypeKey;
        private Optional<UUID> rider = Optional.empty();
        private Optional<UUID> tamable = Optional.empty();
        private Optional<UUID> ownable = Optional.empty();
        private Optional<UUID> projectile = Optional.empty();
        private Optional<UUID> damager = Optional.empty();
        private java.util.LinkedHashMap<String, UUID> nbt = new java.util.LinkedHashMap<>();

        private Builder(UUID entityUuid, String entityTypeKey) {
            this.entityUuid = entityUuid;
            this.entityTypeKey = entityTypeKey;
        }

        public Builder rider(UUID u)        { this.rider      = Optional.ofNullable(u); return this; }
        public Builder tamableOwner(UUID u) { this.tamable    = Optional.ofNullable(u); return this; }
        public Builder ownableOwner(UUID u) { this.ownable    = Optional.ofNullable(u); return this; }
        public Builder projectileOwner(UUID u){this.projectile= Optional.ofNullable(u); return this; }
        public Builder recentDamager(UUID u){ this.damager    = Optional.ofNullable(u); return this; }
        public Builder nbt(String key, UUID u) {
            if (u != null) nbt.put(key, u);
            return this;
        }

        public AttributionInput build() {
            return new AttributionInput(entityUuid, entityTypeKey,
                    rider, tamable, ownable, projectile, damager, nbt);
        }
    }
}
