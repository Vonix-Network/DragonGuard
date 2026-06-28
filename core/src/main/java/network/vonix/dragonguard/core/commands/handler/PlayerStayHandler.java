package network.vonix.dragonguard.core.commands.handler;

/** /dragon stay <name|uuid>  —  dragonguard.player.sit (shared node) */
public final class PlayerStayHandler extends PlayerAiModeHandler {
    @Override protected String mode()        { return "STAY"; }
    @Override protected String description() { return "staying put"; }
}
