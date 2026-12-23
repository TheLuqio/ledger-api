package io.github.theluqio.ledger.transfer;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record DepositRequest(
        @NotNull @Positive @Max(DepositRequest.MAX_AMOUNT_MINOR) Long amountMinor,
        @Size(max = 140) String reference) {

    /** One billion in major units, far below where a BIGINT balance could overflow. */
    static final long MAX_AMOUNT_MINOR = 100_000_000_000L;
}
