package network.vonix.dragonguard.core.attribution;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AttributionResolverTest {

    private static final String TYPE = "isleofberk:night_fury";
    private static final UUID DRAGON = UUID.randomUUID();
    private static final UUID PLAYER = UUID.randomUUID();

    private static AttributionInput.Builder b() {
        return AttributionInput.builder(DRAGON, TYPE);
    }

    // ----- step 1: rider -----

    @Test
    void rider_wins_over_everything() {
        var in = b().rider(PLAYER)
                .tamableOwner(UUID.randomUUID())
                .ownableOwner(UUID.randomUUID())
                .projectileOwner(UUID.randomUUID())
                .recentDamager(UUID.randomUUID())
                .nbt("OwnerUUID", UUID.randomUUID())
                .build();
        var r = AttributionResolver.standalone().resolve(in);
        assertInstanceOf(AttributionResult.Rider.class, r);
        assertEquals(PLAYER, r.actorUuid());
        assertEquals("#mob:" + TYPE, r.sentinel());
        assertEquals(0, r.chainDepth());
    }

    // ----- step 2: tamable -----

    @Test
    void tamable_owner_when_no_rider() {
        var in = b().tamableOwner(PLAYER).ownableOwner(UUID.randomUUID()).build();
        var r = AttributionResolver.standalone().resolve(in);
        assertInstanceOf(AttributionResult.Owner.class, r);
        assertEquals(PLAYER, r.actorUuid());
    }

    // ----- step 2b: ownable -----

    @Test
    void ownable_owner_when_no_tamable() {
        var in = b().ownableOwner(PLAYER).build();
        var r = AttributionResolver.standalone().resolve(in);
        assertInstanceOf(AttributionResult.Owner.class, r);
        assertEquals(PLAYER, r.actorUuid());
    }

    // ----- step 3: projectile chain -----

    @Test
    void projectile_owner_without_lookup_is_treated_as_player() {
        var in = b().projectileOwner(PLAYER).build();
        var r = AttributionResolver.standalone().resolve(in);
        assertInstanceOf(AttributionResult.Projectile.class, r);
        assertEquals(PLAYER, r.actorUuid());
        assertEquals(1, r.chainDepth());
    }

    @Test
    void projectile_recurses_through_lookup_to_rider() {
        UUID intermediate = UUID.randomUUID();
        // intermediate entity is itself ridden by PLAYER
        AttributionInput intermediateIn = AttributionInput.builder(intermediate, "minecraft:skeleton_horse")
                .rider(PLAYER).build();

        var resolver = new AttributionResolver(uuid ->
                uuid.equals(intermediate) ? Optional.of(intermediateIn) : Optional.empty());

        var arrow = b().projectileOwner(intermediate).build();
        var r = resolver.resolve(arrow);
        assertInstanceOf(AttributionResult.Projectile.class, r);
        assertEquals(PLAYER, r.actorUuid());
    }

    @Test
    void projectile_chain_falls_through_when_lookup_returns_no_player() {
        UUID intermediate = UUID.randomUUID();
        // intermediate has no attribution and no damager — yields NaturalSpawn (no player)
        AttributionInput intermediateIn = AttributionInput.builder(intermediate, "minecraft:zombie").build();

        var resolver = new AttributionResolver(uuid ->
                uuid.equals(intermediate) ? Optional.of(intermediateIn) : Optional.empty());

        // Outer entity also has a recent damager — that should be returned (fall-through).
        UUID damager = UUID.randomUUID();
        var outer = b().projectileOwner(intermediate).recentDamager(damager).build();
        var r = resolver.resolve(outer);
        assertInstanceOf(AttributionResult.Indirect.class, r);
        assertEquals(damager, r.actorUuid());
    }

    // ----- step 4: indirect/damage -----

    @Test
    void recent_damager_used_when_no_owner_chain() {
        var in = b().recentDamager(PLAYER).build();
        var r = AttributionResolver.standalone().resolve(in);
        assertInstanceOf(AttributionResult.Indirect.class, r);
        assertEquals(PLAYER, r.actorUuid());
    }

    // ----- step 5: nbt -----

    @Test
    void nbt_well_known_key_is_tamer() {
        var in = b().nbt("deployerUUID", PLAYER).build();
        var r = AttributionResolver.standalone().resolve(in);
        assertInstanceOf(AttributionResult.Tamer.class, r);
        assertEquals(PLAYER, r.actorUuid());
        assertEquals(1, r.chainDepth());
    }

    @Test
    void nbt_unknown_key_still_falls_back_to_tamer() {
        var in = b().nbt("modxyz_master", PLAYER).build();
        var r = AttributionResolver.standalone().resolve(in);
        assertInstanceOf(AttributionResult.Tamer.class, r);
        assertEquals(PLAYER, r.actorUuid());
    }

    @Test
    void nbt_well_known_priority_over_other_keys() {
        Map<String, UUID> nbt = new LinkedHashMap<>();
        UUID other = UUID.randomUUID();
        nbt.put("zzz_garbage", other);
        nbt.put("OwnerUUID", PLAYER);
        var in = new AttributionInput(DRAGON, TYPE,
                Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), nbt);
        var r = AttributionResolver.standalone().resolve(in);
        assertInstanceOf(AttributionResult.Tamer.class, r);
        assertEquals(PLAYER, r.actorUuid());
    }

    // ----- step 6: natural -----

    @Test
    void empty_input_is_natural_spawn() {
        var in = b().build();
        var r = AttributionResolver.standalone().resolve(in);
        assertInstanceOf(AttributionResult.NaturalSpawn.class, r);
        assertNull(r.actorUuid());
        assertFalse(r.hasPlayerActor());
        assertEquals("#mob:" + TYPE, r.sentinel());
    }

    @Test
    void raid_sentinel_yields_natural_raid() {
        var in = b().nbt(AttributionResolver.RAID_NBT_KEY, UUID.randomUUID()).build();
        var r = AttributionResolver.standalone().resolve(in);
        assertInstanceOf(AttributionResult.NaturalRaid.class, r);
        assertNull(r.actorUuid());
    }

    // ----- recursion termination -----

    @Test
    void recursion_bounded_returns_unknown() {
        // Build a self-referential projectile-owner loop and verify we terminate.
        UUID a = UUID.randomUUID();
        var inA = AttributionInput.builder(a, "x:a").projectileOwner(a).build();
        var resolver = new AttributionResolver(uuid ->
                uuid.equals(a) ? Optional.of(inA) : Optional.empty(), 3);
        var r = resolver.resolve(inA);
        // Eventually we cap at maxDepth -> Unknown bubbles up as the projectile chain's terminal
        // -> outer falls through to NaturalSpawn since no other rungs are set.
        assertTrue(r instanceof AttributionResult.NaturalSpawn
                || r instanceof AttributionResult.Unknown);
        assertFalse(r.hasPlayerActor());
    }

    @Test
    void max_depth_zero_rejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new AttributionResolver(u -> Optional.empty(), 0));
    }

    // ----- null safety -----

    @Test
    void null_input_rejected() {
        assertThrows(NullPointerException.class,
                () -> AttributionResolver.standalone().resolve(null));
    }

    @Test
    void null_entity_uuid_rejected() {
        assertThrows(NullPointerException.class,
                () -> new AttributionInput(null, TYPE,
                        Optional.empty(), Optional.empty(), Optional.empty(),
                        Optional.empty(), Optional.empty(), Map.of()));
    }

    @Test
    void null_type_key_rejected() {
        assertThrows(NullPointerException.class,
                () -> new AttributionInput(DRAGON, null,
                        Optional.empty(), Optional.empty(), Optional.empty(),
                        Optional.empty(), Optional.empty(), Map.of()));
    }

    @Test
    void null_optionals_normalize_to_empty() {
        var in = new AttributionInput(DRAGON, TYPE, null, null, null, null, null, null);
        assertNotNull(in.ridingPlayerUuid());
        assertTrue(in.ridingPlayerUuid().isEmpty());
        assertNotNull(in.nbtOwnerCandidates());
        assertTrue(in.nbtOwnerCandidates().isEmpty());
        var r = AttributionResolver.standalone().resolve(in);
        assertInstanceOf(AttributionResult.NaturalSpawn.class, r);
    }

    @Test
    void null_lookup_function_tolerated() {
        var resolver = new AttributionResolver(null);
        var in = b().projectileOwner(PLAYER).build();
        var r = resolver.resolve(in);
        // Null lookup yields Optional.empty() -> shooter uuid treated as player
        assertInstanceOf(AttributionResult.Projectile.class, r);
        assertEquals(PLAYER, r.actorUuid());
    }

    // ----- AttributionResult sentinel helper -----

    @Test
    void sentinel_for_null_type_key() {
        assertEquals("#mob:<null>", AttributionResult.sentinelFor(null));
    }
}
