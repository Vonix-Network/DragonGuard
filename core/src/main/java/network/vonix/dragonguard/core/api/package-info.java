/**
 * DragonGuard core public API.
 *
 * <p>Contains the loader-agnostic interfaces the core engine consumes:
 * {@link network.vonix.dragonguard.core.api.DragonAdapter} (provided by the Forge loader),
 * {@link network.vonix.dragonguard.core.api.LedgerStore} (implemented by the storage module), and
 * {@link network.vonix.dragonguard.core.api.PermsBackend} (implemented by the perms module).
 *
 * <p>This package MUST NOT depend on Minecraft, Forge, or Mixin types.
 */
package network.vonix.dragonguard.core.api;
