# Changelog

All notable changes to **DragonGuard** are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.0.1] - 2026-06-30

**Hotfix: sqlite-jdbc bundling — switch from shade-flat to JarInJar.**

v1.0.0 shaded `sqlite-jdbc` flat into the jar root (185 `org/sqlite/*`
classes). This collides with any other mod on the same server that
*also* bundles sqlite-jdbc properly via Forge's JarInJar — notably
**VonixGuardian v1.1.0+** which JIJs the same library. On Forge 1.18.2
the modlauncher refuses to start when two modules export the same
JPMS package (`org.sqlite`), so both mods would fail to boot.

The build.gradle comment claimed `org.sqlite` was shaded-without-
relocate because Java 17 is "not JPMS-strict". Empirically, the
1.18.2 modlauncher DOES enforce package-uniqueness across mods.
Shading flat is the wrong pattern; JIJ is the right one.

### Fixed

- **JIJ packaging for sqlite-jdbc.** Replaced
  `shaded libs.sqlite.jdbc` with
  `jarJar(group: 'org.xerial', name: 'sqlite-jdbc', version: "[3.46.0.0,)")`.
  Forge's loader extracts it at runtime and dedups across all mods by
  Maven coordinates. No JPMS conflict with VonixGuardian or any other
  Vonix mod that JIJs the same library.
- **shadowJar excludes for `org/sqlite/**` and
  `META-INF/services/java.sql.Driver`** to prevent transitive
  resolution from re-introducing stray sqlite classes into the outer
  jar.
- **Distinct classifier on `jarJar` task output** (`-jarjar.jar`) so
  the ForgeGradle JIJ output never collides with the shadowJar
  output even though they share `build/libs/`.
- **doLast merge step on shadowJar** appends ForgeGradle's
  `META-INF/jarjar/<artifact>.jar` + `metadata.json` into the shadow
  output. This is the canonical pattern that lets JIJ work alongside
  the Shadow plugin on Forge 1.18.x (mirrors VonixGuardian's setup).

### Verified

- Local boot test in `/root/staging/vg-smoketest/forge-1.18.2/` with
  both `dragonguard-forge-1.18.2-1.0.1.jar` and
  `vonixguardian-forge-1.18.2-1.1.2.jar` in `/mods`:
  - `Done (12.349s)` ✓
  - `DragonGuard initialised` + `DragonGuard core booted` ✓
  - `VonixGuardian online` ✓
  - Zero `ResolutionException`, zero `Module ... exports package
    org.sqlite to ...` errors.
- Jar inventory verified:
  - `META-INF/jarjar/sqlite-jdbc-3.46.0.0.jar` present (nested)
  - Zero flat `org/sqlite/*` classes in jar root (was 185 in v1.0.0)
  - 1527 DragonGuard own classes preserved
  - `metadata.json` lists `org.xerial:sqlite-jdbc` with version range
    `[3.46.0.0,)`

### No source-code changes

This is a pure packaging fix. All mod behaviour is unchanged from
v1.0.0; only the way `sqlite-jdbc` is bundled changed.

## [1.0.0] - 2026-06-28

### Added

- Initial public release of DragonGuard for Minecraft Forge 1.18.2.
- Server-side dragon ledger backed by SQLite at
  `world/dragonguard.db` (schema versioned via `PRAGMA user_version=1`).
- Rotating ledger backups under `world/dragonguard-backups/` (daily, retain
  14 days by default).
- Auto-protection of newly tamed dragons via
  `PersistenceRequired=true`, with re-application on chunk load to defeat
  vanilla mob-cap and external culling mods (e.g. *LetMeDespawn*).
- Periodic snapshot sweep (`persistence.sweep-interval-seconds`) of every
  loaded dragon entity.
- Append-only event log: `Tamed`, `Joined`, `Despawned`, `Died`,
  `Restored`, `Renamed`, `OwnerChanged`, `PersistenceForced`,
  `AdminAction`.
- Full `/dragon` player command tree: `list`, `info`, `find`, `locate`,
  `recall`, `rename`, `protect on|off`, `sit`, `stay`, `follow`,
  `transfer initiate|accept|deny`, `disown`, `log`, `help`.
- Full `/dragonadmin` (alias `/dga`) admin command tree: `list`, `info`,
  `audit`, `trace`, `restore at-caller|to-owner|at`, `restore-all`,
  `snapshot one|all`, `set-immortal on|off`, `set-owner`, `forget`,
  `purge dead`, `export json`, `import json`, `backup now|list|restore`,
  `config get|set|reload`, `stats`, `watch`, `unwatch`, `debug dump`,
  `reload`.
- Permission node tree under `dragonguard.player.*`,
  `dragonguard.admin.*`, and `dragonguard.bypass.*`.
- LuckPerms auto-detection; vanilla op-level fallback configurable via
  `permissions.default-op-level` (default `2`).
- `permissions.force-luckperms` switch to refuse start without LuckPerms.
- HOCON config (`config/dragonguard.conf`) with hot reload.
- `species-allowlist` to restrict which entity types are treated as
  dragons.
- JSON export and import of the full ledger.
- Cross-dimension `/dragon recall` with cooldown, stale-snapshot guard,
  and the `dragonguard.player.recall.crossdim` permission.
- Ownership-transfer workflow with TTL
  (`cooldowns.transfer-ttl-seconds`).
- Bypass nodes for cooldown, distance, and ownership checks.
- Rotating admin audit log at `logs/dragonguard-audit.log`
  (retained 30 days).
- In-game branded chat output (`brand.tag`, `brand.color`).

### Changed

- N/A — initial release.

### Security

- None.

### Notes

- This release targets **Forge 1.18.2 only**. Fabric, NeoForge, and
  additional Minecraft versions are planned for v1.1.
- DragonGuard is server-side only. Clients do not need the mod
  installed.

[Unreleased]: https://github.com/VonixNetwork/DragonGuard/compare/v1.0.0...HEAD
[1.0.0]: https://github.com/VonixNetwork/DragonGuard/releases/tag/v1.0.0
