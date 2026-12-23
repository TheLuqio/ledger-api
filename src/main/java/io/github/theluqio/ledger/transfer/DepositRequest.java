package io.github.theluqio.ledger.transfer;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record DepositRequest(
        @Schema(example = "5000", description = "Minor units: 5000 is 50.00 EUR")
        @NotNull @Positive @Max(DepositRequest.MAX_AMOUNT_MINOR) Long amountMinor,
        @Schema(example = "First deposit") @Size(max = 140) String reference) {

    /** One billion in major units, far below where a BIGINT balance could overflow. */
    static final long MAX_AMOUNT_MINOR = 100_000_000_000L;
}
