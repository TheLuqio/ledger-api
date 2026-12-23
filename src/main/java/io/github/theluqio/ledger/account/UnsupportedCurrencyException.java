package io.github.theluqio.ledger.account;

import org.springframework.http.HttpStatus;

import io.github.theluqio.ledger.common.ApiException;

public class UnsupportedCurrencyException extends ApiException {

    public UnsupportedCurrencyException(String currency) {
        super(HttpStatus.BAD_REQUEST, "unsupported-currency", "Unsupported currency",
                "Currency " + currency + " is not supported");
    }
}
