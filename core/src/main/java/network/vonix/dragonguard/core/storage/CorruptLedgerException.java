package network.vonix.dragonguard.core.storage;

/** Wraps SQL / IO failures that strongly suggest a corrupt or unreadable ledger. */
public class CorruptLedgerException extends RuntimeException {
    public CorruptLedgerException(String msg, Throwable cause) { super(msg, cause); }
    public CorruptLedgerException(String msg) { super(msg); }
}
