package io.github.theluqio.ledger.transfer;

public enum TransferStatus {
    /** The money has moved. */
    COMPLETED,
    /** Waits for a fraud review. No money has moved. */
    HELD,
    /** Refused in a fraud review. No money has moved. */
    REJECTED
}
