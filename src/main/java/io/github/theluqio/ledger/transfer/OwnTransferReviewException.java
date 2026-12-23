package io.github.theluqio.ledger.transfer;

import java.util.UUID;

import org.springframework.http.HttpStatus;

import io.github.theluqio.ledger.common.ApiException;

public class OwnTransferReviewException extends ApiException {

    public OwnTransferReviewException(UUID id) {
        super(HttpStatus.FORBIDDEN, "own-transfer-review", "Own transfer",
                "Transfer " + id + " uses one of your accounts, so another reviewer must decide");
    }
}
