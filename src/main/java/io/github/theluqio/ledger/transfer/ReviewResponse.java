package io.github.theluqio.ledger.transfer;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.github.theluqio.ledger.fraud.FraudFlag;

public record ReviewResponse(
        UUID transferId,
        UUID fromAccountId,
        UUID toAccountId,
        long amountMinor,
        String currency,
        String reference,
        Instant createdAt,
        List<FraudFlag> reasons) {

    static ReviewResponse from(Transfer transfer, List<FraudFlag> reasons) {
        return new ReviewResponse(transfer.getId(), transfer.getFromAccountId(), transfer.getToAccountId(),
                transfer.getAmountMinor(), transfer.getCurrency(), transfer.getReference(),
                transfer.getCreatedAt(), reasons);
    }
}
