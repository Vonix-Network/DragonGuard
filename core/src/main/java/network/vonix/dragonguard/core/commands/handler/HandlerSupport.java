package network.vonix.dragonguard.core.commands.handler;

import network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot;
import network.vonix.dragonguard.core.api.LedgerStore;
import network.vonix.dragonguard.core.commands.CommandHandler;
import network.vonix.dragonguard.core.commands.CommandHandler.CommandContext;
import network.vonix.dragonguard.core.commands.msg.Messages;

import java.util.Optional;
import java.util.UUID;

/**
 * Shared helpers for handlers. Package-private; tests live in same package.
 */
final class HandlerSupport {
    private HandlerSupport() {}

    /** Resolve a dragon by short id, full uuid, or display name (case-insensitive). */
    static Optional<DragonSnapshot> resolveDragon(CommandContext ctx, String token) {
        // try uuid
        try {
            UUID u = UUID.fromString(token);
            return ctx.services().ledger().latest(u);
        } catch (IllegalArgumentException ignored) { /* not a uuid */ }

        LedgerStore ledger = ctx.services().ledger();
        // try short-id prefix or name on caller's roster first
        for (DragonSnapshot s : ledger.byOwner(ctx.sender())) {
            if (s.entityUuid().toString().startsWith(token)) return Optional.of(s);
            if (token.equalsIgnoreCase(s.displayName())) return Optional.of(s);
        }
        return Optional.empty();
    }

    /** True if sender owns the dragon, OR has bypass.ownership / admin.*. */
    static boolean isOwnerOrBypass(CommandContext ctx, DragonSnapshot s) {
        if (ctx.isConsole()) return true;
        if (s.ownerUuid().map(o -> o.equals(ctx.sender())).orElse(Boolean.FALSE)) return true;
        return ctx.services().perms().hasPermission(ctx.sender(), "dragonguard.bypass.ownership")
            || ctx.services().perms().hasPermission(ctx.sender(), "dragonguard.admin.*");
    }

    /** Resolve a player token (name or uuid) to a UUID via the adapter. */
    static Optional<UUID> resolvePlayer(CommandContext ctx, String token) {
        if (token == null || token.isBlank()) return Optional.empty();
        try { return Optional.of(UUID.fromString(token)); }
        catch (IllegalArgumentException ignored) { /* fall through */ }
        String resolved = ctx.services().adapter().resolvePlayerName(safeNameToUuid(token));
        // The adapter can't reverse-resolve names from inside core; the loader
        // is expected to have pre-resolved name→UUID into args. If we got here
        // it means the caller passed a raw name; we just return empty so the
        // handler reports playerNotFound.
        if ("<unknown>".equals(resolved)) return Optional.empty();
        // We cannot synthesise a UUID; report not found.
        return Optional.empty();
    }

    private static UUID safeNameToUuid(String name) {
        // Deterministic placeholder — real reverse-lookup happens loader-side.
        return UUID.nameUUIDFromBytes(("offlineplayer:" + name).getBytes());
    }
}
