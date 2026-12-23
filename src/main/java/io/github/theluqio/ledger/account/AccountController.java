package io.github.theluqio.ledger.account;

import java.net.URI;
import java.security.Principal;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Accounts")
@RestController
@RequestMapping("/api/v1/accounts")
class AccountController {

    private final AccountService accountService;

    AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @Operation(summary = "Open an account for yourself")
    @ApiResponse(responseCode = "201", description = "Account opened")
    @ApiResponse(responseCode = "400", description = "Invalid input or unsupported currency")
    @PostMapping
    ResponseEntity<AccountResponse> open(Principal user, @Valid @RequestBody CreateAccountRequest request) {
        Account account = accountService.open(user.getName(), request.ownerName(), request.currency());
        return ResponseEntity.created(URI.create("/api/v1/accounts/" + account.getId()))
                .body(AccountResponse.from(account));
    }

    @Operation(summary = "Get one of your accounts and its balance")
    @ApiResponse(responseCode = "200", description = "The account")
    @ApiResponse(responseCode = "404", description = "Unknown account, or not yours")
    @GetMapping("/{id}")
    AccountResponse get(Principal user, @PathVariable("id") UUID id) {
        return AccountResponse.from(accountService.get(user.getName(), id));
    }
}
