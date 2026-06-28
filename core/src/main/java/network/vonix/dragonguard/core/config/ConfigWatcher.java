package network.vonix.dragonguard.core.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Optional NIO file watcher on {@code <serverDir>/config/dragonguard.conf}.
 *
 * <p>On a CREATE/MODIFY event the file is re-loaded via {@link ConfigLoader#load(Path)}
 * and the resulting {@link DragonGuardConfig} is delivered to the provided
 * {@link Consumer}. Parse / validation failures are logged but do NOT kill the
 * watcher — the previous in-memory config remains in effect upstream.</p>
 *
 * <p>Hot-reload safety: the consumer is always invoked on the watcher thread;
 * downstream is expected to install the new config atomically (e.g. via
 * volatile reference). The watcher itself is idempotent — {@link #close()} is
 * safe to call from any thread.</p>
 */
public final class ConfigWatcher implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger("network.vonix.dragonguard");

    private final Path serverDir;
    private final Path configFile;
    private final Consumer<DragonGuardConfig> onChange;
    private final WatchService watchService;
    private final Thread thread;
    private final AtomicBoolean running = new AtomicBoolean(true);

    private ConfigWatcher(Path serverDir, Consumer<DragonGuardConfig> onChange) throws IOException {
        this.serverDir = serverDir;
        this.configFile = ConfigLoader.configFile(serverDir);
        this.onChange = onChange;
        this.watchService = FileSystems.getDefault().newWatchService();
        configFile.getParent().register(watchService,
                StandardWatchEventKinds.ENTRY_MODIFY,
                StandardWatchEventKinds.ENTRY_CREATE);
        this.thread = new Thread(this::run, "DragonGuard-ConfigWatcher");
        this.thread.setDaemon(true);
    }

    /** Start a watcher. Caller owns the returned instance and must {@link #close()} it. */
    public static ConfigWatcher start(Path serverDir, Consumer<DragonGuardConfig> onChange) throws IOException {
        ConfigWatcher w = new ConfigWatcher(serverDir, onChange);
        w.thread.start();
        return w;
    }

    private void run() {
        while (running.get()) {
            WatchKey key;
            try {
                key = watchService.take();
            } catch (ClosedWatchServiceException | InterruptedException ex) {
                return;
            }
            boolean touched = false;
            for (WatchEvent<?> ev : key.pollEvents()) {
                Object ctx = ev.context();
                if (ctx instanceof Path p && p.getFileName().toString().equals(configFile.getFileName().toString())) {
                    touched = true;
                }
            }
            key.reset();
            if (touched) {
                // small coalesce window — editors often write 2-3 events back-to-back
                try { Thread.sleep(50); } catch (InterruptedException ignored) { return; }
                try {
                    DragonGuardConfig fresh = ConfigLoader.load(serverDir);
                    onChange.accept(fresh);
                } catch (ConfigValidationException ex) {
                    LOG.warn("Config reload rejected: {}", ex.getMessage());
                } catch (RuntimeException ex) {
                    LOG.warn("Config reload failed", ex);
                }
            }
        }
    }

    @Override
    public void close() {
        if (!running.compareAndSet(true, false)) return;
        try { watchService.close(); } catch (IOException ignored) {}
        thread.interrupt();
    }
}
