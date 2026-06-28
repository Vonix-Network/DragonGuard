package network.vonix.dragonguard.core.commands;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.commands.CommandHandler.CommandContext;
import network.vonix.dragonguard.core.commands.CommandHandler.CommandResult;
import network.vonix.dragonguard.core.commands.handler.*;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class PlayerHandlerTests {

    private final FakeServices fx = new FakeServices();
    private final UUID player = UUID.randomUUID();
    private final UUID dragonId = UUID.randomUUID();

    private CommandContext ctx(Map<String,Object> args) {
        return new CommandContext(player, false, args, fx.svc());
    }

    private void seedDragon(UUID owner) {
        fx.ledger.upsert(FakeServices.snapshot(dragonId, owner, "Toothless"));
    }

    // ── PlayerListHandler ────────────────────────────────────────────────

    @Test void list_happy() {
        seedDragon(player);
        CommandResult r = new PlayerListHandler().execute(ctx(Map.of("page", 1)));
        assertTrue(r.ok());
        assertTrue(r.messages().stream().anyMatch(m -> m.contains("Toothless")));
    }

    @Test void list_empty() {
        CommandResult r = new PlayerListHandler().execute(ctx(Map.of()));
        assertTrue(r.ok());
        assertTrue(r.messages().get(0).contains("no tracked dragons"));
    }

    @Test void list_console_rejected() {
        CommandResult r = new PlayerListHandler().execute(
            new CommandContext(player, true, Map.of(), fx.svc()));
        assertFalse(r.ok());
    }

    // ── PlayerInfoHandler ────────────────────────────────────────────────

    @Test void info_happy() {
        seedDragon(player);
        CommandResult r = new PlayerInfoHandler().execute(ctx(Map.of("dragon", dragonId.toString())));
        assertTrue(r.ok());
        assertTrue(r.messages().stream().anyMatch(m -> m.contains("Toothless")));
    }

    @Test void info_missing_arg() {
        CommandResult r = new PlayerInfoHandler().execute(ctx(Map.of()));
        assertFalse(r.ok());
        assertTrue(r.messages().get(0).contains("dragon"));
    }

    @Test void info_not_found() {
        CommandResult r = new PlayerInfoHandler().execute(ctx(Map.of("dragon", UUID.randomUUID().toString())));
        assertFalse(r.ok());
    }

    @Test void info_not_owner() {
        seedDragon(UUID.randomUUID()); // someone else owns
        CommandResult r = new PlayerInfoHandler().execute(ctx(Map.of("dragon", dragonId.toString())));
        assertFalse(r.ok());
        assertTrue(r.messages().get(0).contains("do not own"));
    }

    // ── PlayerFindHandler ────────────────────────────────────────────────

    @Test void find_happy() {
        seedDragon(player);
        CommandResult r = new PlayerFindHandler().execute(ctx(Map.of("dragon", dragonId.toString())));
        assertTrue(r.ok());
    }

    @Test void find_missing_arg() {
        assertFalse(new PlayerFindHandler().execute(ctx(Map.of())).ok());
    }

    @Test void find_not_found() {
        assertFalse(new PlayerFindHandler().execute(ctx(Map.of("dragon", UUID.randomUUID().toString()))).ok());
    }

    // ── PlayerLocateHandler ──────────────────────────────────────────────

    @Test void locate_happy() {
        seedDragon(player);
        CommandResult r = new PlayerLocateHandler().execute(ctx(Map.of("dragon", dragonId.toString())));
        assertTrue(r.ok());
    }

    @Test void locate_missing_arg() {
        assertFalse(new PlayerLocateHandler().execute(ctx(Map.of())).ok());
    }

    // ── PlayerRecallHandler ──────────────────────────────────────────────

    @Test void recall_happy() {
        seedDragon(player);
        CommandResult r = new PlayerRecallHandler().execute(ctx(Map.of("dragon", dragonId.toString())));
        assertTrue(r.ok());
        assertTrue(r.messages().get(0).contains("recalled"));
    }

    @Test void recall_console_rejected() {
        CommandResult r = new PlayerRecallHandler().execute(
            new CommandContext(player, true, Map.of("dragon", dragonId.toString()), fx.svc()));
        assertFalse(r.ok());
    }

    @Test void recall_missing_arg() {
        assertFalse(new PlayerRecallHandler().execute(ctx(Map.of())).ok());
    }

    @Test void recall_not_owner() {
        seedDragon(UUID.randomUUID());
        assertFalse(new PlayerRecallHandler().execute(ctx(Map.of("dragon", dragonId.toString()))).ok());
    }

    @Test void recall_teleport_failure() {
        seedDragon(player);
        fx.adapter.teleportOk = false;
        CommandResult r = new PlayerRecallHandler().execute(ctx(Map.of("dragon", dragonId.toString())));
        assertFalse(r.ok());
    }

    // ── PlayerRenameHandler ──────────────────────────────────────────────

    @Test void rename_happy() {
        seedDragon(player);
        CommandResult r = new PlayerRenameHandler().execute(ctx(Map.of("dragon", dragonId.toString(), "name", "Smaug")));
        assertTrue(r.ok());
        assertEquals("Smaug", fx.ledger.rows.get(dragonId).displayName());
    }

    @Test void rename_missing_args() {
        assertFalse(new PlayerRenameHandler().execute(ctx(Map.of())).ok());
        assertFalse(new PlayerRenameHandler().execute(ctx(Map.of("dragon", dragonId.toString()))).ok());
    }

    @Test void rename_not_owner() {
        seedDragon(UUID.randomUUID());
        assertFalse(new PlayerRenameHandler().execute(
            ctx(Map.of("dragon", dragonId.toString(), "name", "X"))).ok());
    }

    @Test void rename_not_found() {
        assertFalse(new PlayerRenameHandler().execute(
            ctx(Map.of("dragon", UUID.randomUUID().toString(), "name", "X"))).ok());
    }

    // ── PlayerProtectHandler ─────────────────────────────────────────────

    @Test void protect_on_happy() {
        seedDragon(player);
        CommandResult r = new PlayerProtectHandler().execute(
            ctx(Map.of("dragon", dragonId.toString(), "mode", "on")));
        assertTrue(r.ok());
        assertTrue(r.messages().get(0).contains("ENABLED"));
    }

    @Test void protect_off_happy() {
        seedDragon(player);
        CommandResult r = new PlayerProtectHandler().execute(
            ctx(Map.of("dragon", dragonId.toString(), "mode", "off")));
        assertTrue(r.ok());
        assertTrue(r.messages().get(0).contains("DISABLED"));
    }

    @Test void protect_invalid_mode() {
        seedDragon(player);
        assertFalse(new PlayerProtectHandler().execute(
            ctx(Map.of("dragon", dragonId.toString(), "mode", "yolo"))).ok());
    }

    @Test void protect_missing_args() {
        assertFalse(new PlayerProtectHandler().execute(ctx(Map.of())).ok());
    }

    @Test void protect_persistence_failure() {
        seedDragon(player);
        fx.adapter.persistenceOk = false;
        assertFalse(new PlayerProtectHandler().execute(
            ctx(Map.of("dragon", dragonId.toString(), "mode", "on"))).ok());
    }

    // ── sit / stay / follow ──────────────────────────────────────────────

    @Test void sit_happy() {
        seedDragon(player);
        assertTrue(new PlayerSitHandler().execute(ctx(Map.of("dragon", dragonId.toString()))).ok());
    }
    @Test void stay_happy() {
        seedDragon(player);
        assertTrue(new PlayerStayHandler().execute(ctx(Map.of("dragon", dragonId.toString()))).ok());
    }
    @Test void follow_happy() {
        seedDragon(player);
        assertTrue(new PlayerFollowHandler().execute(ctx(Map.of("dragon", dragonId.toString()))).ok());
    }
    @Test void sit_missing_arg() {
        assertFalse(new PlayerSitHandler().execute(ctx(Map.of())).ok());
    }
    @Test void sit_not_owner() {
        seedDragon(UUID.randomUUID());
        assertFalse(new PlayerSitHandler().execute(ctx(Map.of("dragon", dragonId.toString()))).ok());
    }

    // ── Transfer ─────────────────────────────────────────────────────────

    @Test void transfer_initiate_happy() {
        seedDragon(player);
        UUID target = UUID.randomUUID();
        CommandResult r = new PlayerTransferInitiateHandler().execute(
            ctx(Map.of("dragon", dragonId.toString(), "target", target)));
        assertTrue(r.ok());
    }

    @Test void transfer_initiate_self() {
        seedDragon(player);
        CommandResult r = new PlayerTransferInitiateHandler().execute(
            ctx(Map.of("dragon", dragonId.toString(), "target", player)));
        assertFalse(r.ok());
    }

    @Test void transfer_initiate_missing() {
        assertFalse(new PlayerTransferInitiateHandler().execute(ctx(Map.of())).ok());
    }

    @Test void transfer_accept_happy() {
        assertTrue(new PlayerTransferAcceptHandler().execute(ctx(Map.of())).ok());
    }

    @Test void transfer_deny_happy() {
        assertTrue(new PlayerTransferDenyHandler().execute(ctx(Map.of())).ok());
    }

    @Test void transfer_accept_console_rejected() {
        CommandResult r = new PlayerTransferAcceptHandler().execute(
            new CommandContext(player, true, Map.of(), fx.svc()));
        assertFalse(r.ok());
    }

    // ── Disown ───────────────────────────────────────────────────────────

    @Test void disown_happy() {
        seedDragon(player);
        CommandResult r = new PlayerDisownHandler().execute(ctx(Map.of("dragon", dragonId.toString())));
        assertTrue(r.ok());
        assertTrue(fx.ledger.rows.get(dragonId).ownerUuid().isEmpty());
    }

    @Test void disown_not_owner() {
        seedDragon(UUID.randomUUID());
        assertFalse(new PlayerDisownHandler().execute(ctx(Map.of("dragon", dragonId.toString()))).ok());
    }

    @Test void disown_missing() {
        assertFalse(new PlayerDisownHandler().execute(ctx(Map.of())).ok());
    }

    // ── Log ──────────────────────────────────────────────────────────────

    @Test void log_happy() {
        seedDragon(player);
        fx.ledger.appendEvent(new network.vonix.dragonguard.core.events.DragonEvent.Renamed(
            dragonId, System.currentTimeMillis(), "old", "new"));
        CommandResult r = new PlayerLogHandler().execute(ctx(Map.of("dragon", dragonId.toString())));
        assertTrue(r.ok());
        assertTrue(r.messages().stream().anyMatch(m -> m.contains("Renamed")));
    }

    @Test void log_missing_arg() {
        assertFalse(new PlayerLogHandler().execute(ctx(Map.of())).ok());
    }

    @Test void log_not_owner() {
        seedDragon(UUID.randomUUID());
        assertFalse(new PlayerLogHandler().execute(ctx(Map.of("dragon", dragonId.toString()))).ok());
    }

    // ── Help ─────────────────────────────────────────────────────────────

    @Test void help_always_ok() {
        assertTrue(new PlayerHelpHandler().execute(ctx(Map.of())).ok());
    }
}
