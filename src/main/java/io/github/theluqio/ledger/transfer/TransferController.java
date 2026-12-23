package io.github.theluqio.ledger.transfer;

import java.net.URI;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class TransferController {

    private final TransferService transferService;

    TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    @PostMapping("/transfers")
    ResponseEntity<TransferResponse> transfer(@Valid @RequestBody CreateTransferRequest request) {
        return created(transferService.transfer(request));
    }

    @PostMapping("/accounts/{id}/deposits")
    ResponseEntity<TransferResponse> deposit(@PathVariable("id") UUID accountId,
            @Valid @RequestBody DepositRequest request) {
        return created(transferService.deposit(accountId, request));
    }

    @GetMapping("/transfers/{id}")
    TransferResponse get(@PathVariable("id") UUID id) {
        return transferService.get(id);
    }

    private static ResponseEntity<TransferResponse> created(TransferResponse transfer) {
        return ResponseEntity.created(URI.create("/api/v1/transfers/" + transfer.id())).body(transfer);
    }
}
