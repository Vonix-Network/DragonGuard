# Changelog

All notable changes to **DragonGuard** are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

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
