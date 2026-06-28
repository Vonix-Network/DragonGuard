/**
 * SQLite-backed implementation of {@link network.vonix.dragonguard.core.api.LedgerStore}
 * plus daily JSON backup scheduling. Schema is pinned to SHARED-CONTRACTS.md §3
 * via {@code PRAGMA user_version = 1}.
 */
package network.vonix.dragonguard.core.storage;
