package io.github.theluqio.ledger.account;

import java.util.UUID;

import org.springframework.http.HttpStatus;

import io.github.theluqio.ledger.common.ApiException;

public class InsufficientFundsException extends ApiException {

    public InsufficientFundsException(UUID id) {
        super(HttpStatus.UNPROCESSABLE_CONTENT, "insufficient-funds", "Insufficient funds",
                "Account " + id + " does not have enough money for this transfer");
    }
}
