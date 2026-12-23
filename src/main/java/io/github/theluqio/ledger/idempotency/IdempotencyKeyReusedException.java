package io.github.theluqio.ledger.idempotency;

import org.springframework.http.HttpStatus;

import io.github.theluqio.ledger.common.ApiException;

public class IdempotencyKeyReusedException extends ApiException {

    public IdempotencyKeyReusedException() {
        super(HttpStatus.UNPROCESSABLE_CONTENT, "idempotency-key-reused", "Idempotency key reused",
                "This Idempotency-Key was already used for a different request");
    }
}
