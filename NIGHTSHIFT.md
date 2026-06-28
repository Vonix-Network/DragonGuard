# DragonGuard — Autonomous Build Plan (v1.0.0)

**Target:** Forge 1.18.2 — Isle of Berk "Claws of Berk" modpack (server-side companion mod)
**Authorization:** Full autonomous, 10-agent fan-out, no micromanage
**Build location:** /root/DEV/DragonGuard (VPS), NOT the live server
**Live server:** READ-ONLY intel source (jar inspection, configs, logs)

## Intel summary

- **Dragon mods detected on live server:**
  - `isleofberk-1.2.0` — modId=`isleofberk`, package `com.GACMD.isleofberk.*`, dragons in `entity.dragons.{nightfury, lightfury, nightlight, deadlynadder, gronckle, montrous_nightmare, skrill, speedstinger}`. **All extend `ADragonBase extends net.minecraft.world.entity.TamableAnimal`** — vanilla TamableAnimal owner UUID applies.
  - `infernos-HTTYD-1.7.2` — modId=`inferno`, package `net.redgitreds.inferno.entity.*`
  - `dred_dragons-2.0.2` — modId=`dred_dragons`, MCreator-built, package `net.mcreator.new_berk.*`
  - `iobvariantloader-2.6.2` — modId=`iobvariantloader`, package `nordmods.iobvariantloader.*` (Mixin-based variant layer)
  - Plus: `dragon_wars_variants`, `dragon_fire_variants`, `DragonsOfTheCosmos`, `hybridsplus`, `IoBAddons`, `domesticationinnovation`

- **Despawn culprit candidates:**
  - `letmedespawn-forge-1.3.2b` — Mixin-based despawn override on `EntityMixin`, `MobMixin`, `MinecraftServerMixin`. **Likely cause #1.**
  - `AI-Improvements-1.18.2-0.5.2` — entity tick/AI changes
  - **Recent crashes**: `ServerHangWatchdog` killed server mid-tick (60s tick). Force-kill while chunks unloading can drop unsaved tamed entities. **Likely cause #2.**

- **Toolchain:** Java 17 + Java 21 available, gradle installed, openjdk-21 default.
- **LuckPerms-Forge-5.4.26**: present → reflection-only perms integration available.

## Architecture (locked)

Per `minecraft-mod-development` skill: pure-Java engine + thin Forge 1.18.2 loader glue.

```
DragonGuard/
├── core/                                    Pure Java, NO MC deps
│   ├── src/main/java/network/vonix/dragonguard/core/
│   │   ├── api/             public interfaces (DragonAdapter, LedgerStore, PermsBackend)
│   │   ├── storage/         SQLite ledger, NBT blob storage, JSON backups
│   │   ├── tracker/         tracking state, sweep ticker, suspect-despawn detector
│   │   ├── restore/         NBT rehydration logic (loader-agnostic)
│   │   ├── commands/        command tree definitions (loader registers via Brigadier glue)
│   │   ├── reflection/      contract (NO actual reflection — loader provides Forge-side adapter)
│   │   ├── perms/           permission node abstraction + LuckPerms-or-OP-fallback decision
│   │   ├── config/          HOCON config schema, hot-reload, validation
│   │   ├── log/             audit log + dragon-event log
│   │   ├── attribution/     universal owner-resolution (TamableAnimal/OwnableEntity/Projectile)
│   │   └── events/          DragonEvent records (TAMED, JOINED, DESPAWNED_SUSPECT, RESTORED, ...)
│   └── src/test/java/...    JUnit 5 tests, ~80%+ on storage/restore/attribution
│
├── mc-1.18.2/forge/                         Forge loader glue (Java 17, FG6)
│   ├── src/main/java/network/vonix/dragonguard/mc/v1_18_2/forge/
│   │   ├── DragonGuardForge.java            Mod entry, lifecycle hooks
│   │   ├── adapter/                         Forge-side reflection: scan IoB/Inferno/Dred classes
│   │   ├── events/                          Event subscriptions (EntityJoinWorldEvent etc.)
│   │   ├── commands/                        Brigadier registration
│   │   ├── compass/                         Vanilla compass with LodestonePos NBT
│   │   └── helpbook/                        Patchouli-free chat-book GUI
│   └── src/main/resources/
│       ├── META-INF/mods.toml               Forge 1.18.2 schema (mandatory=true)
│       └── pack.mcmeta
│
├── SHARED-CONTRACTS.md                      Cross-subagent type contracts
├── NIGHTSHIFT.md                            This file
├── README.md
├── CHANGELOG.md                             Keep-a-Changelog
├── LICENSE                                  MIT
├── .gitignore
├── settings.gradle                          profile-based include
├── build.gradle
├── gradle.properties
├── gradle/libs.versions.toml
└── .github/workflows/build.yml              Forge 1.18.2 matrix build + release
```

## Wave plan

- **Wave 0** ✅ Scaffold, intel pull, contracts. (parent thread, DONE)
- **Wave 1** ─ 8 parallel subagents, modules-only (no central wiring):
  - A: `core/api` + `core/events` (records + interfaces)
  - B: `core/storage` (SQLite ledger + JSON backup + NBT blob serialization)
  - C: `core/tracker` (sweep state machine + suspect-despawn detector)
  - D: `core/restore` (NBT rehydration + restore policy + cooldowns)
  - E: `core/attribution` (universal owner resolution per skill chain)
  - F: `core/commands` (command tree DEFINITION — Brigadier registration in loader glue)
  - G: `core/perms` (perms abstraction + LuckPerms-or-OP-fallback decision)
  - H: `core/config` (HOCON schema + hot-reload + validation)
- **Wave 2** ─ Parent thread, ~15 min: wire the core facade `DragonGuardCore.java` per pitfall #2a-bis (read actual public surface first). Build core, run tests.
- **Wave 3** ─ 4 parallel subagents for Forge 1.18.2 loader:
  - I: Loader entry + Forge events (EntityJoinWorldEvent, ServerStartingEvent, etc.) + reflection scanner for dragon entity classes
  - J: Brigadier command registration + tellraw output
  - K: Compass tracker (vanilla compass + LodestonePos NBT) + chat-book help GUI
  - L: README + CHANGELOG + LICENSE + CI matrix
- **Wave 4** ─ Parent thread: live boot smoketest with real IoB jars on dev rig at `/root/staging/vg-smoketest/forge-1.18.2:25566`. Verify mod loads, commands register, ledger DB creates, dragon attribution works.
- **Wave 5** ─ v1.0.0 tag, GH release, jar in dist/. Skip live-server deploy (operator absent — leave jar ready, deploy on his return per server-restart-maintenance skill).

## Out of scope for v1.0.0

- Fabric/NeoForge loaders (mod targets Forge 1.18.2 only — pack is Forge-locked)
- BlueMap web overlay
- Cross-server (Velocity) dragon transfer
- Web dashboard
- Client-side custom Screen GUI (chat-book covers it, server-only)

## Standing rules

- ROOT user, no sudo prefix
- All subagents: modules-only, NO edits to facade `DragonGuardCore.java`, NO edits to loader entry
- All subagents: report public surface they shipped (interfaces, method signatures) for parent wiring
- Stop subagent work at `gradle :core:compileJava` clean — no full build attempts (parent does final build)
- Keep-a-Changelog from commit 1, SemVer strict, vendor-independent (no Bukkit/Paper APIs)
- Industry-grade: SLF4J logging, executor lifecycle, exception isolation, all DB ops in try-with-resources
