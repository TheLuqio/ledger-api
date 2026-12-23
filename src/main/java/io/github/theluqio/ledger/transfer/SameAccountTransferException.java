package io.github.theluqio.ledger.transfer;

import org.springframework.http.HttpStatus;

import io.github.theluqio.ledger.common.ApiException;

public class SameAccountTransferException extends ApiException {

    public SameAccountTransferException() {
        super(HttpStatus.BAD_REQUEST, "same-account-transfer", "Same account transfer",
                "An account cannot transfer money to itself");
    }
}
