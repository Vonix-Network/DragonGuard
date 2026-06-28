package network.vonix.dragonguard.core.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class ConfigLoaderTest {

    @Test
    void loadsDefaultsWhenMissing(@TempDir Path serverDir) throws IOException {
        DragonGuardConfig cfg = ConfigLoader.load(serverDir);

        // file was created
        assertTrue(Files.exists(ConfigLoader.configFile(serverDir)));

        // defaults match SHARED-CONTRACTS §6 verbatim
        assertEquals("dragonguard.db", cfg.database().file());
        assertEquals(24, cfg.database().backupIntervalHours());
        assertEquals(14, cfg.database().backupRetainDays());
        assertEquals("dragonguard-backups", cfg.database().backupDir());

        assertTrue(cfg.persistence().autoProtectTamed());
        assertTrue(cfg.persistence().enforceOnLoad());
        assertEquals(300, cfg.persistence().sweepIntervalSeconds());

        assertEquals(300, cfg.cooldowns().recallSeconds());
        assertTrue(cfg.cooldowns().recallCrossDim());
        assertEquals(60, cfg.cooldowns().transferTtlSeconds());

        assertEquals(7, cfg.restore().maxSnapshotAgeDays());
        assertTrue(cfg.restore().warnStale());

        assertTrue(cfg.metrics().bstatsEnabled());

        assertEquals("[DragonGuard]", cfg.brand().tag());
        assertEquals("gold", cfg.brand().color());

        assertFalse(cfg.permissions().forceLuckperms());
        assertEquals(2, cfg.permissions().defaultOpLevel());

        assertEquals(List.of(), cfg.speciesAllowlist());
    }

    @Test
    void partialOverridesPreserveDefaults(@TempDir Path serverDir) throws IOException {
        Path file = ConfigLoader.configFile(serverDir);
        Files.createDirectories(file.getParent());
        Files.writeString(file, """
                dragonguard {
                  cooldowns { recall-seconds = 42 }
                  brand { color = "red" }
                  species-allowlist = [ "isleofberk:night_fury", "isleofberk:light_fury" ]
                }
                """);
        DragonGuardConfig cfg = ConfigLoader.load(serverDir);
        assertEquals(42, cfg.cooldowns().recallSeconds());
        // unspecified cooldown sub-keys still default
        assertTrue(cfg.cooldowns().recallCrossDim());
        assertEquals(60, cfg.cooldowns().transferTtlSeconds());
        // unrelated default preserved
        assertEquals("dragonguard.db", cfg.database().file());
        assertEquals("[DragonGuard]", cfg.brand().tag());
        assertEquals("red", cfg.brand().color());
        assertEquals(List.of("isleofberk:night_fury", "isleofberk:light_fury"),
                cfg.speciesAllowlist());
    }

    @Test
    void invalidHoconThrowsWithPath(@TempDir Path serverDir) throws IOException {
        Path file = ConfigLoader.configFile(serverDir);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "dragonguard { cooldowns { recall-seconds = -1 } }");
        ConfigValidationException ex = assertThrows(ConfigValidationException.class,
                () -> ConfigLoader.load(serverDir));
        assertTrue(ex.path().contains("recall-seconds"), "path=" + ex.path());
        assertTrue(ex.getMessage().contains("recall-seconds"));
    }

    @Test
    void invalidOpLevelThrows(@TempDir Path serverDir) throws IOException {
        Path file = ConfigLoader.configFile(serverDir);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "dragonguard { permissions { default-op-level = 9 } }");
        ConfigValidationException ex = assertThrows(ConfigValidationException.class,
                () -> ConfigLoader.load(serverDir));
        assertEquals("dragonguard.permissions.default-op-level", ex.path());
    }

    @Test
    void malformedHoconThrows(@TempDir Path serverDir) throws IOException {
        Path file = ConfigLoader.configFile(serverDir);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "dragonguard { this is not hocon =====");
        assertThrows(ConfigValidationException.class, () -> ConfigLoader.load(serverDir));
    }

    @Test
    void getSetRoundtrip(@TempDir Path serverDir) throws IOException {
        DragonGuardConfig cfg = ConfigLoader.load(serverDir);
        assertEquals(300, ConfigKey.COOLDOWNS_RECALL_SECONDS.get(cfg));

        DragonGuardConfig updated = ConfigLoader.with(cfg, ConfigKey.COOLDOWNS_RECALL_SECONDS, "120");
        assertEquals(120, updated.cooldowns().recallSeconds());

        DragonGuardConfig brand = ConfigLoader.with(updated, ConfigKey.BRAND_COLOR, "aqua");
        assertEquals("aqua", brand.brand().color());

        DragonGuardConfig species = ConfigLoader.with(brand, ConfigKey.SPECIES_ALLOWLIST,
                "[\"isleofberk:night_fury\", \"isleofberk:light_fury\"]");
        assertEquals(List.of("isleofberk:night_fury", "isleofberk:light_fury"),
                species.speciesAllowlist());

        // save + reload round-trip
        ConfigLoader.save(serverDir, species);
        DragonGuardConfig reloaded = ConfigLoader.load(serverDir);
        assertEquals(species, reloaded);
    }

    @Test
    void ofPathResolvesKeys() {
        assertEquals(ConfigKey.BRAND_TAG, ConfigKey.ofPath("brand.tag"));
        assertEquals(ConfigKey.BRAND_TAG, ConfigKey.ofPath("dragonguard.brand.tag"));
        assertThrows(ConfigValidationException.class, () -> ConfigKey.ofPath("does.not.exist"));
    }

    @Test
    void parseRejectsBadInt() {
        assertThrows(ConfigValidationException.class,
                () -> ConfigKey.COOLDOWNS_RECALL_SECONDS.parse("abc"));
    }

    @Test
    void setRejectsValueThatFailsValidation(@TempDir Path serverDir) throws IOException {
        DragonGuardConfig cfg = ConfigLoader.load(serverDir);
        assertThrows(ConfigValidationException.class,
                () -> ConfigLoader.with(cfg, ConfigKey.COOLDOWNS_RECALL_SECONDS, "-5"));
    }

    @Test
    void watcherFiresOnChange(@TempDir Path serverDir) throws Exception {
        ConfigLoader.load(serverDir); // create default file
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<DragonGuardConfig> seen = new AtomicReference<>();

        try (ConfigWatcher ignored = ConfigWatcher.start(serverDir, cfg -> {
            seen.set(cfg);
            latch.countDown();
        })) {
            // give the watch service a moment to arm
            Thread.sleep(200);

            // modify the file
            Path file = ConfigLoader.configFile(serverDir);
            Files.writeString(file, """
                    dragonguard {
                      cooldowns { recall-seconds = 777 }
                    }
                    """, StandardOpenOption.TRUNCATE_EXISTING);

            assertTrue(latch.await(15, TimeUnit.SECONDS),
                    "watcher did not fire within timeout");
            assertNotNull(seen.get());
            assertEquals(777, seen.get().cooldowns().recallSeconds());
        }
    }
}
