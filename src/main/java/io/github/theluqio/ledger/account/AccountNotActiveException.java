package io.github.theluqio.ledger.account;

import java.util.UUID;

import org.springframework.http.HttpStatus;

import io.github.theluqio.ledger.common.ApiException;

public class AccountNotActiveException extends ApiException {

    public AccountNotActiveException(UUID id, AccountStatus status) {
        super(HttpStatus.CONFLICT, "account-not-active", "Account not active",
                "Account " + id + " is " + status);
    }
}
