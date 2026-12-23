package io.github.theluqio.ledger.account;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateAccountRequest(
        @Schema(example = "Ada Lovelace") @NotBlank @Size(max = 100) String ownerName,
        @Schema(example = "EUR", description = "EUR, USD or GBP")
        @NotNull @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter ISO 4217 code, for example EUR")
        String currency) {
}
