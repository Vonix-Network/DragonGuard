package network.vonix.dragonguard.core.storage;

import network.vonix.dragonguard.core.api.LedgerStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Schedules daily rolling JSON backups produced via {@link LedgerStore#exportJson(Path)}.
 *
 * <p>Backups are written to {@code &lt;backupDir&gt;/dragonguard-YYYY-MM-DD.json} and pruned
 * past {@code retainDays}. Both the cadence and retention come from config (see
 * {@code dragonguard.database.backup-*} in SHARED-CONTRACTS.md §6).
 */
public final class BackupScheduler implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger("network.vonix.dragonguard");
    private static final String PREFIX = "dragonguard-";
    private static final String SUFFIX = ".json";

    private final LedgerStore ledger;
    private final Path backupDir;
    private final Duration interval;
    private final int retainDays;
    private final ScheduledExecutorService exec;
    private volatile ScheduledFuture<?> task;

    public BackupScheduler(LedgerStore ledger, Path backupDir, Duration interval, int retainDays) {
        this.ledger = ledger;
        this.backupDir = backupDir;
        this.interval = interval;
        this.retainDays = retainDays;
        this.exec = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "dragonguard-backup");
            t.setDaemon(true);
            return t;
        });
    }

    public void start() {
        long ms = Math.max(1000L, interval.toMillis());
        task = exec.scheduleAtFixedRate(this::runOnceQuietly, ms, ms, TimeUnit.MILLISECONDS);
        LOG.info("Backup scheduler started: interval={} retainDays={} dir={}", interval, retainDays, backupDir);
    }

    /** Returns the path written. */
    public Path runOnce() throws IOException {
        Files.createDirectories(backupDir);
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        Path out = backupDir.resolve(PREFIX + today + SUFFIX);
        ledger.exportJson(out);
        prune();
        return out;
    }

    private void runOnceQuietly() {
        try {
            runOnce();
        } catch (Exception e) {
            LOG.warn("Daily backup failed", e);
        }
    }

    /** Visible for tests. */
    void prune() throws IOException {
        if (!Files.isDirectory(backupDir)) return;
        Instant cutoff = Instant.now().minus(Duration.ofDays(Math.max(1, retainDays)));
        List<Path> doomed = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(backupDir, PREFIX + "*" + SUFFIX)) {
            for (Path p : ds) {
                if (Files.getLastModifiedTime(p).toInstant().isBefore(cutoff)) {
                    doomed.add(p);
                }
            }
        }
        for (Path p : doomed) {
            try { Files.deleteIfExists(p); } catch (IOException ignored) {}
        }
    }

    @Override
    public void close() {
        if (task != null) task.cancel(false);
        exec.shutdownNow();
    }
}
