package network.vonix.dragonguard.core.commands.handler;

/** /dragon follow <name|uuid>  —  dragonguard.player.follow */
public final class PlayerFollowHandler extends PlayerAiModeHandler {
    @Override protected String mode()        { return "FOLLOW"; }
    @Override protected String description() { return "following you"; }
}
