package network.vonix.dragonguard.core.commands;

import network.vonix.dragonguard.core.commands.CommandHandler.CommandContext;
import network.vonix.dragonguard.core.commands.CommandHandler.CommandResult;
import network.vonix.dragonguard.core.commands.handler.admin.*;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class AdminHandlerTests {

    private final FakeServices fx = new FakeServices();
    private final UUID admin = UUID.randomUUID();
    private final UUID dragonId = UUID.randomUUID();
    private final UUID otherOwner = UUID.randomUUID();

    private CommandContext ctx(Map<String,Object> args) {
        return new CommandContext(admin, false, args, fx.svc());
    }

    private void seedDragon() {
        fx.ledger.upsert(FakeServices.snapshot(dragonId, otherOwner, "Toothless"));
    }

    // ── list ─────────────────────────────────────────────────────────────

    @Test void list_player_happy() {
        seedDragon();
        CommandResult r = new AdminListHandler().execute(
            ctx(Map.of("mode", "player", "target", otherOwner)));
        assertTrue(r.ok());
    }

    @Test void list_player_missing_target() {
        assertFalse(new AdminListHandler().execute(ctx(Map.of("mode", "player"))).ok());
    }

    @Test void list_lost_happy() {
        seedDragon();
        assertTrue(new AdminListHandler().execute(ctx(Map.of("mode", "lost"))).ok());
    }

    @Test void list_all_happy() {
        seedDragon();
        assertTrue(new AdminListHandler().execute(ctx(Map.of("mode", "all"))).ok());
    }

    @Test void list_orphan_happy() {
        fx.ledger.upsert(FakeServices.snapshot(dragonId, null, "wild"));
        assertTrue(new AdminListHandler().execute(ctx(Map.of("mode", "orphan"))).ok());
    }

    @Test void list_invalid_mode() {
        assertFalse(new AdminListHandler().execute(ctx(Map.of("mode", "wat"))).ok());
    }

    // ── info ─────────────────────────────────────────────────────────────

    @Test void info_happy() {
        seedDragon();
        assertTrue(new AdminInfoHandler().execute(ctx(Map.of("dragon", dragonId))).ok());
    }
    @Test void info_missing_arg() { assertFalse(new AdminInfoHandler().execute(ctx(Map.of())).ok()); }
    @Test void info_not_found() {
        assertFalse(new AdminInfoHandler().execute(ctx(Map.of("dragon", UUID.randomUUID()))).ok());
    }

    // ── audit ────────────────────────────────────────────────────────────

    @Test void audit_no_player() { assertTrue(new AdminAuditHandler().execute(ctx(Map.of())).ok()); }
    @Test void audit_with_player() {
        assertTrue(new AdminAuditHandler().execute(ctx(Map.of("target", otherOwner))).ok());
    }

    // ── trace ────────────────────────────────────────────────────────────

    @Test void trace_happy_empty() {
        assertTrue(new AdminTraceHandler().execute(ctx(Map.of("dragon", dragonId))).ok());
    }
    @Test void trace_missing_arg() { assertFalse(new AdminTraceHandler().execute(ctx(Map.of())).ok()); }

    // ── restore ──────────────────────────────────────────────────────────

    @Test void restore_at_caller_happy() {
        seedDragon();
        CommandResult r = new AdminRestoreHandler().execute(
            ctx(Map.of("dragon", dragonId, "mode", "at-caller")));
        assertTrue(r.ok());
    }

    @Test void restore_to_owner_happy() {
        seedDragon();
        assertTrue(new AdminRestoreHandler().execute(
            ctx(Map.of("dragon", dragonId, "mode", "to-owner"))).ok());
    }

    @Test void restore_at_coords_happy() {
        seedDragon();
        Map<String,Object> args = new HashMap<>();
        args.put("dragon", dragonId);
        args.put("mode", "at");
        args.put("dim", "minecraft:overworld");
        args.put("x", 1); args.put("y", 64); args.put("z", 2);
        assertTrue(new AdminRestoreHandler().execute(ctx(args)).ok());
    }

    @Test void restore_at_coords_missing() {
        seedDragon();
        assertFalse(new AdminRestoreHandler().execute(
            ctx(Map.of("dragon", dragonId, "mode", "at"))).ok());
    }

    @Test void restore_missing_arg() {
        assertFalse(new AdminRestoreHandler().execute(ctx(Map.of())).ok());
    }

    @Test void restore_not_found() {
        assertFalse(new AdminRestoreHandler().execute(
            ctx(Map.of("dragon", UUID.randomUUID(), "mode", "at-caller"))).ok());
    }

    @Test void restore_facade_failure() {
        seedDragon();
        fx.restore.nextResult = RestoreFacade.Result.fail("boom");
        assertFalse(new AdminRestoreHandler().execute(
            ctx(Map.of("dragon", dragonId, "mode", "at-caller"))).ok());
    }

    @Test void restore_unbound_facade() {
        seedDragon();
        var svcNoRestore = new CommandHandler.CommandServices(fx.ledger, fx.adapter, fx.perms);
        var c = new CommandContext(admin, false, Map.of("dragon", dragonId, "mode", "at-caller"), svcNoRestore);
        assertFalse(new AdminRestoreHandler().execute(c).ok());
    }

    // ── restore-all ──────────────────────────────────────────────────────

    @Test void restore_all_happy() {
        assertTrue(new AdminRestoreAllHandler().execute(ctx(Map.of("target", otherOwner))).ok());
    }
    @Test void restore_all_missing() {
        assertFalse(new AdminRestoreAllHandler().execute(ctx(Map.of())).ok());
    }

    // ── snapshot ─────────────────────────────────────────────────────────

    @Test void snapshot_all_happy() {
        assertTrue(new AdminSnapshotHandler().execute(ctx(Map.of("mode", "all"))).ok());
    }
    @Test void snapshot_one_happy() {
        assertTrue(new AdminSnapshotHandler().execute(ctx(Map.of("dragon", dragonId))).ok());
    }
    @Test void snapshot_missing_arg() {
        assertFalse(new AdminSnapshotHandler().execute(ctx(Map.of())).ok());
    }

    // ── set-immortal ─────────────────────────────────────────────────────

    @Test void setImmortal_on_happy() {
        assertTrue(new AdminSetImmortalHandler().execute(
            ctx(Map.of("dragon", dragonId, "mode", "on"))).ok());
    }
    @Test void setImmortal_off_happy() {
        assertTrue(new AdminSetImmortalHandler().execute(
            ctx(Map.of("dragon", dragonId, "mode", "off"))).ok());
    }
    @Test void setImmortal_invalid_mode() {
        assertFalse(new AdminSetImmortalHandler().execute(
            ctx(Map.of("dragon", dragonId, "mode", "wat"))).ok());
    }
    @Test void setImmortal_missing() {
        assertFalse(new AdminSetImmortalHandler().execute(ctx(Map.of())).ok());
    }
    @Test void setImmortal_failure() {
        fx.adapter.persistenceOk = false;
        assertFalse(new AdminSetImmortalHandler().execute(
            ctx(Map.of("dragon", dragonId, "mode", "on"))).ok());
    }

    // ── set-owner ────────────────────────────────────────────────────────

    @Test void setOwner_happy() {
        seedDragon();
        UUID newOwner = UUID.randomUUID();
        assertTrue(new AdminSetOwnerHandler().execute(
            ctx(Map.of("dragon", dragonId, "target", newOwner))).ok());
        assertEquals(newOwner, fx.ledger.rows.get(dragonId).ownerUuid().orElseThrow());
    }
    @Test void setOwner_missing() {
        assertFalse(new AdminSetOwnerHandler().execute(ctx(Map.of("dragon", dragonId))).ok());
    }
    @Test void setOwner_not_found() {
        assertFalse(new AdminSetOwnerHandler().execute(
            ctx(Map.of("dragon", UUID.randomUUID(), "target", UUID.randomUUID()))).ok());
    }

    // ── forget ───────────────────────────────────────────────────────────

    @Test void forget_unconfirmed() {
        seedDragon();
        assertFalse(new AdminForgetHandler().execute(ctx(Map.of("dragon", dragonId))).ok());
        assertTrue(fx.ledger.rows.containsKey(dragonId));
    }

    @Test void forget_confirmed() {
        seedDragon();
        assertTrue(new AdminForgetHandler().execute(
            ctx(Map.of("dragon", dragonId, "confirm", "confirm"))).ok());
        assertTrue(fx.ledger.forgotten.contains(dragonId));
    }

    @Test void forget_missing() {
        assertFalse(new AdminForgetHandler().execute(ctx(Map.of())).ok());
    }

    // ── purge dead ───────────────────────────────────────────────────────

    @Test void purge_happy() {
        assertTrue(new AdminPurgeDeadHandler().execute(ctx(Map.of("days", 30))).ok());
    }
    @Test void purge_missing() {
        assertFalse(new AdminPurgeDeadHandler().execute(ctx(Map.of())).ok());
    }
    @Test void purge_invalid() {
        assertFalse(new AdminPurgeDeadHandler().execute(ctx(Map.of("days", 0))).ok());
    }

    // ── export / import ──────────────────────────────────────────────────

    @Test void export_happy() {
        assertTrue(new AdminExportJsonHandler().execute(ctx(Map.of("path", "/tmp/out.json"))).ok());
        assertTrue(fx.ledger.exported);
    }
    @Test void export_missing() {
        assertFalse(new AdminExportJsonHandler().execute(ctx(Map.of())).ok());
    }
    @Test void import_happy() {
        assertTrue(new AdminImportJsonHandler().execute(
            ctx(Map.of("path", "/tmp/in.json", "replace", "--replace"))).ok());
        assertTrue(fx.ledger.importedReplace);
    }
    @Test void import_missing() {
        assertFalse(new AdminImportJsonHandler().execute(ctx(Map.of())).ok());
    }

    // ── backup ───────────────────────────────────────────────────────────

    @Test void backup_now_happy() {
        assertTrue(new AdminBackupHandler().execute(ctx(Map.of("mode", "now"))).ok());
    }
    @Test void backup_list_happy() {
        assertTrue(new AdminBackupHandler().execute(ctx(Map.of("mode", "list"))).ok());
    }
    @Test void backup_restore_happy() {
        assertTrue(new AdminBackupHandler().execute(
            ctx(Map.of("mode", "restore", "ts", "2025-06-28"))).ok());
    }
    @Test void backup_restore_missing_ts() {
        assertFalse(new AdminBackupHandler().execute(ctx(Map.of("mode", "restore"))).ok());
    }
    @Test void backup_missing_mode() {
        assertFalse(new AdminBackupHandler().execute(ctx(Map.of())).ok());
    }

    // ── config ───────────────────────────────────────────────────────────

    @Test void config_get_happy() {
        assertTrue(new AdminConfigHandler().execute(ctx(Map.of("mode", "get", "key", "a.b"))).ok());
    }
    @Test void config_set_happy() {
        assertTrue(new AdminConfigHandler().execute(
            ctx(Map.of("mode", "set", "key", "a.b", "value", "1"))).ok());
    }
    @Test void config_reload_happy() {
        assertTrue(new AdminConfigHandler().execute(ctx(Map.of("mode", "reload"))).ok());
    }
    @Test void config_set_missing_value() {
        assertFalse(new AdminConfigHandler().execute(ctx(Map.of("mode", "set", "key", "a"))).ok());
    }
    @Test void config_invalid_mode() {
        assertFalse(new AdminConfigHandler().execute(ctx(Map.of("mode", "wat"))).ok());
    }

    // ── stats / watch / unwatch / debug / reload ─────────────────────────

    @Test void stats_happy() {
        seedDragon();
        assertTrue(new AdminStatsHandler().execute(ctx(Map.of())).ok());
    }
    @Test void watch_happy() {
        assertTrue(new AdminWatchHandler().execute(ctx(Map.of("dragon", dragonId))).ok());
    }
    @Test void watch_missing() {
        assertFalse(new AdminWatchHandler().execute(ctx(Map.of())).ok());
    }
    @Test void unwatch_happy() {
        assertTrue(new AdminUnwatchHandler().execute(ctx(Map.of("dragon", dragonId))).ok());
    }
    @Test void unwatch_missing() {
        assertFalse(new AdminUnwatchHandler().execute(ctx(Map.of())).ok());
    }
    @Test void debug_dump_happy() {
        assertTrue(new AdminDebugDumpHandler().execute(ctx(Map.of())).ok());
    }
    @Test void reload_happy() {
        assertTrue(new AdminReloadHandler().execute(ctx(Map.of())).ok());
    }
}
