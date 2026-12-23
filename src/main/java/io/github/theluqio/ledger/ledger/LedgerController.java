package io.github.theluqio.ledger.ledger;

import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.theluqio.ledger.common.PageResponse;

@RestController
class LedgerController {

    private final LedgerService ledgerService;

    LedgerController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    @GetMapping("/api/v1/accounts/{id}/entries")
    PageResponse<LedgerEntryResponse> entries(@PathVariable("id") UUID accountId,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return PageResponse.from(ledgerService.findByAccount(accountId, page, size), LedgerEntryResponse::from);
    }
}
