package network.vonix.dragonguard.core.storage;

import network.vonix.dragonguard.core.api.LedgerStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BackupSchedulerTest {

    @Test
    void runOnceWritesAndPrunes(@TempDir Path tmp) throws IOException {
        Path dbDir = tmp.resolve("db");
        Path backupDir = tmp.resolve("bk");
        Files.createDirectories(backupDir);

        // Seed an old-looking backup file.
        Path stale = backupDir.resolve("dragonguard-2000-01-01.json");
        Files.writeString(stale, "{}");
        Files.setLastModifiedTime(stale,
                java.nio.file.attribute.FileTime.fromMillis(0L));

        try (SqliteLedgerStore store = new SqliteLedgerStore(dbDir.resolve("ledger.db"));
             BackupScheduler scheduler = new BackupScheduler(
                     (LedgerStore) store, backupDir, Duration.ofMinutes(60), 1)) {

            store.upsert(TestSnapshots.live(UUID.randomUUID(), UUID.randomUUID(), "sp:a", 0, 0, 0));
            Path written = scheduler.runOnce();

            assertTrue(Files.exists(written));
            assertTrue(Files.size(written) > 0);
            assertFalse(Files.exists(stale), "old backup should be pruned");
        }
    }
}
