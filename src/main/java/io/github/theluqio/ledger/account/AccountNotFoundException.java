package io.github.theluqio.ledger.account;

import java.util.UUID;

import org.springframework.http.HttpStatus;

import io.github.theluqio.ledger.common.ApiException;

public class AccountNotFoundException extends ApiException {

    public AccountNotFoundException(UUID id) {
        super(HttpStatus.NOT_FOUND, "account-not-found", "Account not found",
                "No account with id " + id);
    }
}
