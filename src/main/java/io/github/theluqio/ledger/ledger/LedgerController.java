package io.github.theluqio.ledger.ledger;

import java.security.Principal;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.theluqio.ledger.common.PageResponse;

@Tag(name = "Accounts")
@RestController
class LedgerController {

    private final LedgerService ledgerService;

    LedgerController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    @Operation(summary = "List the ledger entries of one of your accounts, newest first")
    @ApiResponse(responseCode = "200", description = "One page of entries")
    @ApiResponse(responseCode = "400", description = "Invalid page or size")
    @ApiResponse(responseCode = "404", description = "Unknown account, or not yours")
    @GetMapping("/api/v1/accounts/{id}/entries")
    PageResponse<LedgerEntryResponse> entries(Principal user, @PathVariable("id") UUID accountId,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return PageResponse.from(ledgerService.findByAccount(user.getName(), accountId, page, size),
                LedgerEntryResponse::from);
    }
}
