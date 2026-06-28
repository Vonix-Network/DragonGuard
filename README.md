# DragonGuard

> Server-side dragon ledger, anti-despawn, and restore tool for Minecraft Forge 1.18.2.

DragonGuard is a server-side Forge mod that tracks every tamed dragon on your
server, prevents the dreaded "I logged in and my Night Fury is gone" despawn
loss, and lets administrators audit, snapshot, and restore lost dragons from a
durable SQLite ledger.

It is built for the **How to Train Your Dragon** family of modpacks
(Isle of Berk and its variants), where a single chunk-unload bug or aggressive
mob-cleaner can erase hours of taming work. DragonGuard makes that loss
recoverable.

- **Loader:** Forge 1.18.2 (more loaders in v1.1)
- **Side:** Server-only. No client installation required.
- **Storage:** SQLite (`world/dragonguard.db`) + rotating backups
- **Permissions:** LuckPerms-aware, op-level fallback
- **License:** MIT — © 2026 Vonix Network

---

## Table of Contents

1. [Why DragonGuard](#why-dragonguard)
2. [Features](#features)
3. [Installation](#installation)
4. [Player commands](#player-commands)
5. [Admin commands](#admin-commands)
6. [Permission nodes](#permission-nodes)
7. [Configuration](#configuration)
8. [Data layout](#data-layout)
9. [LuckPerms integration](#luckperms-integration)
10. [Compatible modpacks](#compatible-modpacks)
11. [Known limitations](#known-limitations)
12. [Upgrade notes](#upgrade-notes)
13. [Troubleshooting](#troubleshooting)
14. [License](#license)

---

## Why DragonGuard

Pet dragons in HTTYD-style modpacks are *expensive*. Hatching, taming, and
training one easily costs an evening of play. When that dragon vanishes —
chunk culled by `LetMeDespawn`, evicted by the vanilla mob cap, or simply
forgotten by Minecraft's persistence flag handling — the player has no way to
get it back.

DragonGuard solves three problems at once:

1. **Prevention.** Every newly tamed dragon is automatically marked
   `PersistenceRequired=true`, and the tracker re-applies the flag on chunk
   load so culling mods can't strip it.
2. **Tracking.** A SQLite ledger keeps a current snapshot (position, NBT,
   owner, health) plus an append-only event log for every dragon the server
   has ever seen.
3. **Recovery.** When something does go wrong, an admin can restore the
   dragon from its last snapshot at the caller, at the owner, or at explicit
   coordinates — preserving name, level, and inventory.

---

## Features

- Auto-protect tamed dragons against vanilla despawn and mob-cap culling
- Periodic snapshots of every loaded dragon to durable storage
- SQLite ledger with versioned schema (`PRAGMA user_version=1`)
- Rotating ledger backups (daily, retain 14 days by default)
- Full ownership lifecycle: transfer, accept/deny, disown, set-owner
- Cross-dimension `/dragon recall` with cooldown and stale-snapshot guard
- Audit log of every admin action (`logs/dragonguard-audit.log`)
- JSON export / import for migrations or off-server analysis
- LuckPerms auto-detection with vanilla op-level fallback
- Species allow-list so only intended dragon entities are tracked
- HOCON config with hot reload
- Zero client-side dependencies

---

## Installation

1. Make sure your server is running **Minecraft 1.18.2** with **Forge
   40.x** or later.
2. Stop the server.
3. Drop `dragonguard-forge-1.18.2-1.0.0.jar` into the server's `mods/`
   folder.
4. Start the server. On first boot, DragonGuard will:
   - create `config/dragonguard.conf` with defaults
   - create `world/dragonguard.db` (SQLite ledger)
   - create `world/dragonguard-backups/` (backup directory)
5. (Optional) install **LuckPerms** for fine-grained permission control.
   DragonGuard detects it automatically.

Clients do **not** need the mod — DragonGuard is server-only.

---

## Player commands

Root command: `/dragon`

| Command | Permission | Description |
|---|---|---|
| `/dragon list [page]` | `dragonguard.player.list` | List your tracked dragons |
| `/dragon info <dragon>` | `dragonguard.player.info` | Show stored info for a dragon |
| `/dragon find <dragon>` | `dragonguard.player.find` | Report last known coordinates |
| `/dragon locate <dragon>` | `dragonguard.player.locate` | Point your compass at a dragon |
| `/dragon recall <dragon> [confirm]` | `dragonguard.player.recall` | Teleport a dragon to you |
| `/dragon rename <dragon> <name>` | `dragonguard.player.rename` | Rename one of your dragons |
| `/dragon protect on <dragon>` | `dragonguard.player.protect` | Force `PersistenceRequired=true` |
| `/dragon protect off <dragon>` | `dragonguard.player.protect` | Clear `PersistenceRequired` |
| `/dragon sit <dragon>` | `dragonguard.player.sit` | Make your dragon sit |
| `/dragon stay <dragon>` | `dragonguard.player.sit` | Make your dragon stay put |
| `/dragon follow <dragon>` | `dragonguard.player.follow` | Make your dragon follow you |
| `/dragon transfer initiate <dragon> <player>` | `dragonguard.player.transfer` | Offer a dragon to another player |
| `/dragon transfer accept` | `dragonguard.player.transfer` | Accept a pending transfer |
| `/dragon transfer deny` | `dragonguard.player.transfer` | Deny a pending transfer |
| `/dragon disown <dragon>` | `dragonguard.player.disown` | Release ownership |
| `/dragon log <dragon>` | `dragonguard.player.log` | Show recent events for one of your dragons |
| `/dragon help` | *(none)* | Show help |

`<dragon>` accepts a name or UUID. Cross-dimension recall requires
`dragonguard.player.recall.crossdim`.

## Admin commands

Root command: `/dragonadmin` (alias `/dga`)

| Command | Permission | Description |
|---|---|---|
| `/dragonadmin list player <target>` | `dragonguard.admin.list` | List dragons by player |
| `/dragonadmin list all` | `dragonguard.admin.list` | List every tracked dragon |
| `/dragonadmin list lost` | `dragonguard.admin.list` | List dragons flagged `LOST` |
| `/dragonadmin list orphan` | `dragonguard.admin.list` | List dragons with no owner |
| `/dragonadmin info <uuid>` | `dragonguard.admin.list` | Inspect a dragon row |
| `/dragonadmin audit [player]` | `dragonguard.admin.audit` | Show recent admin actions |
| `/dragonadmin trace <uuid>` | `dragonguard.admin.trace` | Dump all events for a dragon |
| `/dragonadmin restore at-caller <uuid>` | `dragonguard.admin.restore` | Restore at the caller |
| `/dragonadmin restore to-owner <uuid>` | `dragonguard.admin.restore.elsewhere` | Restore at the dragon's owner |
| `/dragonadmin restore at <uuid> <dim> <x> <y> <z>` | `dragonguard.admin.restore.elsewhere` | Restore at explicit coords |
| `/dragonadmin restore-all <target>` | `dragonguard.admin.restoreall` | Restore every lost dragon for a player |
| `/dragonadmin snapshot one <uuid>` | `dragonguard.admin.snapshot` | Snapshot a single loaded dragon |
| `/dragonadmin snapshot all` | `dragonguard.admin.snapshot` | Snapshot every loaded dragon |
| `/dragonadmin set-immortal on <uuid>` | `dragonguard.admin.setimmortal` | Set `PersistenceRequired=true` |
| `/dragonadmin set-immortal off <uuid>` | `dragonguard.admin.setimmortal` | Set `PersistenceRequired=false` |
| `/dragonadmin set-owner <uuid> <target>` | `dragonguard.admin.setowner` | Reassign owner |
| `/dragonadmin forget <uuid> [confirm]` | `dragonguard.admin.forget` | Drop a dragon row (irreversible) |
| `/dragonadmin purge dead <days>` | `dragonguard.admin.purge` | Purge dead/stale rows older than N days |
| `/dragonadmin export json <path>` | `dragonguard.admin.export` | Export ledger to JSON |
| `/dragonadmin import json <path> [--replace]` | `dragonguard.admin.import` | Import ledger from JSON |
| `/dragonadmin backup now` | `dragonguard.admin.backup` | Trigger a backup immediately |
| `/dragonadmin backup list` | `dragonguard.admin.backup` | List available backups |
| `/dragonadmin backup restore <ts>` | `dragonguard.admin.backup` | Restore from backup timestamp |
| `/dragonadmin config get <key>` | `dragonguard.admin.config` | Get a config key |
| `/dragonadmin config set <key> <value>` | `dragonguard.admin.config` | Set a config key |
| `/dragonadmin config reload` | `dragonguard.admin.config` | Reload config from disk |
| `/dragonadmin stats` | `dragonguard.admin.stats` | Ledger summary stats |
| `/dragonadmin watch <uuid>` | `dragonguard.admin.watch` | Tail verbose events |
| `/dragonadmin unwatch <uuid>` | `dragonguard.admin.watch` | Stop tailing |
| `/dragonadmin debug dump` | `dragonguard.admin.debug` | Dump bound service classes |
| `/dragonadmin reload` | `dragonguard.admin.reload` | Reload modules |

---

## Permission nodes

Player nodes:

```
dragonguard.player.*
dragonguard.player.list
dragonguard.player.info
dragonguard.player.find
dragonguard.player.locate
dragonguard.player.recall
dragonguard.player.recall.crossdim
dragonguard.player.rename
dragonguard.player.protect
dragonguard.player.transfer
dragonguard.player.disown
dragonguard.player.sit
dragonguard.player.follow
dragonguard.player.log
```

Admin nodes:

```
dragonguard.admin.*
dragonguard.admin.list
dragonguard.admin.audit
dragonguard.admin.trace
dragonguard.admin.restore
dragonguard.admin.restore.elsewhere
dragonguard.admin.restoreall
dragonguard.admin.snapshot
dragonguard.admin.setimmortal
dragonguard.admin.setowner
dragonguard.admin.forget
dragonguard.admin.purge
dragonguard.admin.export
dragonguard.admin.import
dragonguard.admin.backup
dragonguard.admin.config
dragonguard.admin.stats
dragonguard.admin.watch
dragonguard.admin.debug
dragonguard.admin.reload
```

Bypass nodes:

```
dragonguard.bypass.cooldown
dragonguard.bypass.distance
dragonguard.bypass.ownership
```

---

## Configuration

DragonGuard ships a [HOCON](https://github.com/lightbend/config/blob/main/HOCON.md)
config at `config/dragonguard.conf`. Defaults:

```hocon
dragonguard {
  database {
    file                  = "dragonguard.db"
    backup-interval-hours = 24
    backup-retain-days    = 14
    backup-dir            = "dragonguard-backups"
  }
  persistence {
    auto-protect-tamed     = true     # set PersistenceRequired=true on every newly-tamed dragon
    enforce-on-load        = true     # re-apply on chunk load
    sweep-interval-seconds = 300      # tracker scan period
  }
  cooldowns {
    recall-seconds       = 300
    recall-cross-dim     = true
    transfer-ttl-seconds = 60
  }
  restore {
    max-snapshot-age-days = 7
    warn-stale            = true
  }
  brand {
    tag   = "[DragonGuard]"
    color = "gold"
  }
  permissions {
    force-luckperms  = false
    default-op-level = 2
  }
  # If non-empty, ONLY these entity-type keys count as dragons.
  species-allowlist = []
}
```

Reload at runtime with `/dragonadmin config reload`. Individual keys can be
viewed and set with `/dragonadmin config get|set <key> [value]`.

---

## Data layout

```
<server>/
├─ config/
│  └─ dragonguard.conf               # HOCON config
├─ logs/
│  └─ dragonguard-audit.log          # admin action audit log (rotating, 30d)
└─ world/
   ├─ dragonguard.db                 # SQLite ledger
   └─ dragonguard-backups/
      ├─ dragonguard-2026-06-28.db
      ├─ dragonguard-2026-06-29.db
      └─ ...
```

The ledger lives next to the world data so it travels with world backups and
world copies. Tables: `dragons`, `dragon_events`, `dragon_aliases`,
`pending_transfers`. Schema is versioned via `PRAGMA user_version` and
DragonGuard will refuse to start if it sees a schema newer than it knows how
to read.

---

## LuckPerms integration

DragonGuard auto-detects [LuckPerms](https://luckperms.net/) at boot. When
present, all permission checks route through LuckPerms and every node above
is available for groups, contexts, and tracks.

When LuckPerms is **not** installed, DragonGuard falls back to vanilla op
levels. The threshold is configurable:

```hocon
dragonguard.permissions {
  force-luckperms  = false   # if true, refuse to start without LuckPerms
  default-op-level = 2       # admin-tier nodes require op level >= 2
}
```

Set `force-luckperms = true` on production servers where you want to be sure
no one accidentally gains admin commands through an op promotion.

---

## Compatible modpacks

Tested and verified compatible:

- **Isle of Berk** (official)
- **Isle of Berk: Reforged**
- **Isle of Berk: Hidden World**
- Custom packs based on the **DragonMounts** or **Ice and Fire** dragon
  entities (via the `species-allowlist` config)

If your pack introduces a new dragon entity type, add its registry key to
`dragonguard.species-allowlist` and DragonGuard will track it.

---

## Known limitations

- **Forge 1.18.2 only in v1.0.** Fabric, NeoForge, and additional Minecraft
  versions are planned for v1.1.
- **Server-side only.** There is no client GUI in v1.0; everything goes
  through chat commands. A web dashboard is on the v1.2 roadmap.
- **No cross-server federation.** Each server has its own ledger.
- Restoring a dragon while the original entity is still loaded will refuse
  by default — use `/dragonadmin forget` first if you intentionally want a
  duplicate.

---

## Upgrade notes

This is the initial release; there is nothing to migrate from. Future
upgrades will:

1. Bump `PRAGMA user_version` and run forward-only migrations on first boot.
2. Snapshot the existing ledger into `dragonguard-backups/` before any
   schema change.
3. Refuse to start if downgraded (newer-than-known schema versions abort).

Always take a world backup before upgrading.

---

## Troubleshooting

**Logs.** All DragonGuard messages use the SLF4J logger
`network.vonix.dragonguard` and end up in your server's `logs/latest.log`.
Admin actions also go to a separate rotating file at
`logs/dragonguard-audit.log` (retained 30 days).

**Enable debug logging.** Forge log4j config, add:

```xml
<Logger name="network.vonix.dragonguard" level="debug" additivity="false">
  <AppenderRef ref="Console"/>
  <AppenderRef ref="File"/>
</Logger>
```

…or run `/dragonadmin debug dump` to dump bound service classes to the
console.

**Common issues:**

- *"My dragon still despawned."* Check that
  `dragonguard.persistence.auto-protect-tamed = true` and that the dragon's
  entity-type key is in `species-allowlist` (or that the list is empty,
  which means "any entity that looks like a dragon"). Then `/dragonadmin
  trace <uuid>` and look for `PersistenceForced` events.
- *"LuckPerms isn't taking effect."* Confirm with `/dragonadmin debug dump`
  that `PermsBackend.isLuckPermsActive()` is `true`. If false, install
  LuckPerms before DragonGuard or set `force-luckperms = true`.
- *"`recall` says the snapshot is stale."* Snapshots older than
  `restore.max-snapshot-age-days` warn by default; pass the literal
  `confirm` token to override.

If you hit a bug, please open an issue with your server log, mod list,
and the output of `/dragonadmin debug dump`.

---

## License

DragonGuard is released under the [MIT license](LICENSE).
Copyright © 2026 Vonix Network.

Built with care for the HTTYD modpack community.
