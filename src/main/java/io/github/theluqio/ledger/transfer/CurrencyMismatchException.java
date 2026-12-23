package io.github.theluqio.ledger.transfer;

import org.springframework.http.HttpStatus;

import io.github.theluqio.ledger.common.ApiException;

public class CurrencyMismatchException extends ApiException {

    public CurrencyMismatchException(String currency) {
        super(HttpStatus.UNPROCESSABLE_CONTENT, "currency-mismatch", "Currency mismatch",
                "Both accounts must use the transfer currency " + currency);
    }
}
