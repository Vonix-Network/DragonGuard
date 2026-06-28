/**
 * Tracker subsystem: scheduled sweep state machine that reconciles the
 * {@link network.vonix.dragonguard.core.api.LedgerStore} against the
 * loader-provided {@link network.vonix.dragonguard.core.api.DragonAdapter}.
 *
 * <p>Owns no MC types; pure JVM. Subagent C.
 */
package network.vonix.dragonguard.core.tracker;
