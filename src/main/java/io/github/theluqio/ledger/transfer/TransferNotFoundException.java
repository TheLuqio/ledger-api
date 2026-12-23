package io.github.theluqio.ledger.transfer;

import java.util.UUID;

import org.springframework.http.HttpStatus;

import io.github.theluqio.ledger.common.ApiException;

public class TransferNotFoundException extends ApiException {

    public TransferNotFoundException(UUID id) {
        super(HttpStatus.NOT_FOUND, "transfer-not-found", "Transfer not found",
                "No transfer with id " + id);
    }
}
