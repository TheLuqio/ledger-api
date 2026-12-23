package io.github.theluqio.ledger.idempotency;

import org.springframework.http.HttpStatus;

import io.github.theluqio.ledger.common.ApiException;

public class InvalidIdempotencyKeyException extends ApiException {

    public InvalidIdempotencyKeyException() {
        super(HttpStatus.BAD_REQUEST, "invalid-idempotency-key", "Invalid idempotency key",
                "The Idempotency-Key header is required and may have at most 255 characters");
    }
}
