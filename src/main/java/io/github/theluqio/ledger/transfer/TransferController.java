package io.github.theluqio.ledger.transfer;

import java.net.URI;
import java.security.Principal;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Transfers")
@RestController
@RequestMapping("/api/v1")
class TransferController {

    private final TransferService transferService;

    TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    @Operation(summary = "Move money from one of your accounts to any account")
    @ApiResponse(responseCode = "201", description = "Transfer completed, or HELD for a fraud review. A repeated key returns the original")
    @ApiResponse(responseCode = "400", description = "Invalid input or missing Idempotency-Key")
    @ApiResponse(responseCode = "404", description = "Unknown account, or you do not own the paying one")
    @ApiResponse(responseCode = "409", description = "An account is frozen or closed")
    @ApiResponse(responseCode = "422", description = "Insufficient funds, currency mismatch or reused key")
    @PostMapping("/transfers")
    ResponseEntity<TransferResponse> transfer(Principal user,
            @Parameter(required = true, description = "Unique per request, for example a UUID. Repeat it to retry safely.")
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateTransferRequest request) {
        return created(transferService.transfer(user.getName(), idempotencyKey, request));
    }

    @Operation(summary = "Deposit money into an account")
    @ApiResponse(responseCode = "201", description = "Deposit completed, or the original deposit for a repeated key")
    @ApiResponse(responseCode = "400", description = "Invalid input or missing Idempotency-Key")
    @ApiResponse(responseCode = "404", description = "Unknown account")
    @ApiResponse(responseCode = "409", description = "The account is frozen or closed")
    @ApiResponse(responseCode = "422", description = "Reused key")
    @PostMapping("/accounts/{id}/deposits")
    ResponseEntity<TransferResponse> deposit(Principal user,
            @PathVariable("id") UUID accountId,
            @Parameter(required = true, description = "Unique per request, for example a UUID. Repeat it to retry safely.")
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody DepositRequest request) {
        return created(transferService.deposit(user.getName(), idempotencyKey, accountId, request));
    }

    @Operation(summary = "Get a transfer you sent or received, with its two ledger entries")
    @ApiResponse(responseCode = "200", description = "The transfer")
    @ApiResponse(responseCode = "404", description = "Unknown transfer, or not yours")
    @GetMapping("/transfers/{id}")
    TransferResponse get(Principal user, @PathVariable("id") UUID id) {
        return transferService.get(user.getName(), id);
    }

    private static ResponseEntity<TransferResponse> created(TransferResponse transfer) {
        return ResponseEntity.created(URI.create("/api/v1/transfers/" + transfer.id())).body(transfer);
    }
}
