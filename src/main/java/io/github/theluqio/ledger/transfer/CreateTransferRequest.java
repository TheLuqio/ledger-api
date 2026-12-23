package io.github.theluqio.ledger.transfer;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateTransferRequest(
        @Schema(description = "The account that pays") @NotNull UUID fromAccountId,
        @Schema(description = "The account that receives") @NotNull UUID toAccountId,
        @Schema(example = "1050", description = "Minor units: 1050 is 10.50 EUR")
        @NotNull @Positive @Max(DepositRequest.MAX_AMOUNT_MINOR) Long amountMinor,
        @Schema(example = "EUR", description = "Must be the currency of both accounts")
        @NotNull @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter ISO 4217 code, for example EUR")
        String currency,
        @Schema(example = "Rent") @Size(max = 140) String reference) {
}
