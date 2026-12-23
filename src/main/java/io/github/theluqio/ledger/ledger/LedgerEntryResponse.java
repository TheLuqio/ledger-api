package io.github.theluqio.ledger.ledger;

import java.time.Instant;
import java.util.UUID;

public record LedgerEntryResponse(
        Long id,
        UUID transferId,
        UUID accountId,
        EntryDirection direction,
        long amountMinor,
        Instant createdAt) {

    public static LedgerEntryResponse from(LedgerEntry entry) {
        return new LedgerEntryResponse(entry.getId(), entry.getTransferId(), entry.getAccountId(),
                entry.getDirection(), entry.getAmountMinor(), entry.getCreatedAt());
    }
}
