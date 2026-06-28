package network.vonix.dragonguard.core.commands.handler;

/** /dragon sit <name|uuid>  —  dragonguard.player.sit */
public final class PlayerSitHandler extends PlayerAiModeHandler {
    @Override protected String mode()        { return "SIT"; }
    @Override protected String description() { return "sitting"; }
}
