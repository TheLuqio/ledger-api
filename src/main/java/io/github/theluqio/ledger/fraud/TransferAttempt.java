package io.github.theluqio.ledger.fraud;

import java.time.Instant;
import java.util.UUID;

/** What the rules know about a transfer before it is saved. */
public record TransferAttempt(
        UUID fromAccountId,
        long amountMinor,
        Instant recipientOpenedAt,
        Instant at) {
}
