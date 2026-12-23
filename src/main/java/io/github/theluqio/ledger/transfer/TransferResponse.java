package io.github.theluqio.ledger.transfer;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.github.theluqio.ledger.ledger.LedgerEntry;
import io.github.theluqio.ledger.ledger.LedgerEntryResponse;

public record TransferResponse(
        UUID id,
        UUID fromAccountId,
        UUID toAccountId,
        long amountMinor,
        String currency,
        TransferStatus status,
        String reference,
        Instant createdAt,
        List<LedgerEntryResponse> entries) {

    static TransferResponse from(Transfer transfer, List<LedgerEntry> entries) {
        return new TransferResponse(transfer.getId(), transfer.getFromAccountId(), transfer.getToAccountId(),
                transfer.getAmountMinor(), transfer.getCurrency(), transfer.getStatus(),
                transfer.getReference(), transfer.getCreatedAt(),
                entries.stream().map(LedgerEntryResponse::from).toList());
    }
}
