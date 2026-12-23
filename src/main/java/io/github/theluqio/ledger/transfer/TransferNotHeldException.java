package io.github.theluqio.ledger.transfer;

import java.util.UUID;

import org.springframework.http.HttpStatus;

import io.github.theluqio.ledger.common.ApiException;

public class TransferNotHeldException extends ApiException {

    public TransferNotHeldException(UUID id, TransferStatus status) {
        super(HttpStatus.CONFLICT, "transfer-not-held", "Transfer not held",
                "Transfer " + id + " is " + status + " and cannot be reviewed");
    }
}
