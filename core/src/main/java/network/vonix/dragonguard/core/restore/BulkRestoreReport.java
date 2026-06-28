package network.vonix.dragonguard.core.restore;

import java.util.List;
import java.util.UUID;

/**
 * Aggregate report of a {@code restoreAll(ownerUuid)} call.
 *
 * @param ownerUuid     player whose dragons were batch-restored
 * @param attempted     total number of dragons the service tried to restore
 * @param succeeded     subset of {@code attempted} that returned {@link RestoreResult#ok()}
 * @param results       per-dragon results in the order they were processed
 */
public record BulkRestoreReport(
        UUID ownerUuid,
        int attempted,
        int succeeded,
        List<Entry> results
) {
    public BulkRestoreReport {
        results = results == null ? List.of() : List.copyOf(results);
    }

    public int failed() {
        return attempted - succeeded;
    }

    /** One entry per dragon processed by the bulk restore. */
    public record Entry(UUID sourceEntityUuid, RestoreResult result) {}
}
