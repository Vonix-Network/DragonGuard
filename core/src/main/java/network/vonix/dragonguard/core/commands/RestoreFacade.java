package network.vonix.dragonguard.core.commands;

import java.util.Optional;
import java.util.UUID;

/**
 * Thin facade the parent binds to subagent D's RestoreService at wire-up time.
 * Commands depend ONLY on this interface; we don't import the restore package.
 */
public interface RestoreFacade {
    /** Restore a stored dragon at the caller's current position. */
    Result restoreAtCaller(UUID dragon, UUID caller);

    /** Restore at the dragon's stored owner's current position (if online). */
    Result restoreToOwner(UUID dragon, UUID admin);

    /** Restore at explicit coords in a dimension. */
    Result restoreAt(UUID dragon, UUID admin, String dim, double x, double y, double z);

    /** Restore every lost dragon for a player. Returns number restored. */
    BatchResult restoreAllForPlayer(UUID player, UUID admin);

    record Result(boolean ok, String detail, Optional<UUID> newEntityUuid) {
        public static Result ok(UUID nu, String detail) { return new Result(true,  detail, Optional.ofNullable(nu)); }
        public static Result fail(String detail)        { return new Result(false, detail, Optional.empty()); }
    }
    record BatchResult(int restored, int failed, String detail) {}
}
