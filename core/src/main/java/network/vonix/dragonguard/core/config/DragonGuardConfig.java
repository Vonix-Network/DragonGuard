package network.vonix.dragonguard.core.config;

import java.util.List;

/**
 * Immutable, typed view of the {@code dragonguard.*} HOCON namespace.
 *
 * <p>The shape is frozen by SHARED-CONTRACTS.md §6. Sub-records mirror the
 * HOCON sub-objects 1:1 to keep get/set paths trivial.</p>
 */
public record DragonGuardConfig(
        Database database,
        Persistence persistence,
        Cooldowns cooldowns,
        Restore restore,
        Metrics metrics,
        Brand brand,
        Permissions permissions,
        List<String> speciesAllowlist
) {

    public DragonGuardConfig {
        speciesAllowlist = speciesAllowlist == null ? List.of() : List.copyOf(speciesAllowlist);
    }

    public record Database(
            String file,
            int backupIntervalHours,
            int backupRetainDays,
            String backupDir
    ) {}

    public record Persistence(
            boolean autoProtectTamed,
            boolean enforceOnLoad,
            int sweepIntervalSeconds
    ) {}

    public record Cooldowns(
            int recallSeconds,
            boolean recallCrossDim,
            int transferTtlSeconds
    ) {}

    public record Restore(
            int maxSnapshotAgeDays,
            boolean warnStale
    ) {}

    public record Metrics(boolean bstatsEnabled) {}

    public record Brand(String tag, String color) {}

    public record Permissions(boolean forceLuckperms, int defaultOpLevel) {}
}
