package network.vonix.dragonguard.core.tracker;

/**
 * Aggregate counters for one sweep pass.
 *
 * @param scanned       total loaded dragons inspected
 * @param newlyTracked  loaded dragons that were absent from the ledger and got inserted as LIVE
 * @param refreshed     ledger dragons that were still loaded and had their snapshot refreshed
 * @param markedLost    ledger dragons that were LIVE but not present in the loaded set this tick
 * @param skipped       loaded entities whose type-key didn't pass {@code isDragonEntityType}
 * @param errors        per-dragon exceptions caught and swallowed during the sweep
 */
public record SweepResult(
        int scanned,
        int newlyTracked,
        int refreshed,
        int markedLost,
        int skipped,
        int errors
) {
    public static SweepResult empty() {
        return new SweepResult(0, 0, 0, 0, 0, 0);
    }
}
