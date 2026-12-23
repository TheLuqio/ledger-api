package io.github.theluqio.ledger.transfer;

import java.security.Principal;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.theluqio.ledger.common.PageResponse;

@Tag(name = "Fraud reviews")
@RestController
@RequestMapping("/api/v1/reviews")
class ReviewController {

    private final TransferService transferService;

    ReviewController(TransferService transferService) {
        this.transferService = transferService;
    }

    @Operation(summary = "List held transfers and the reasons, oldest first")
    @ApiResponse(responseCode = "200", description = "One page of held transfers")
    @ApiResponse(responseCode = "400", description = "Invalid page or size")
    @GetMapping
    PageResponse<ReviewResponse> held(
            @RequestParam(name = "page", defaultValue = "0") @Min(0) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return transferService.findHeld(page, size);
    }

    @Operation(summary = "Approve a held transfer and move the money")
    @ApiResponse(responseCode = "200", description = "Transfer completed")
    @ApiResponse(responseCode = "403", description = "Not a reviewer, or the transfer uses your own account")
    @ApiResponse(responseCode = "404", description = "Unknown transfer")
    @ApiResponse(responseCode = "409", description = "Transfer is not held, or an account is frozen or closed")
    @ApiResponse(responseCode = "422", description = "The account no longer has enough money")
    @PostMapping("/{transferId}/approve")
    TransferResponse approve(Principal reviewer, @PathVariable("transferId") UUID transferId) {
        return transferService.approve(reviewer.getName(), transferId);
    }

    @Operation(summary = "Reject a held transfer, no money moves")
    @ApiResponse(responseCode = "200", description = "Transfer rejected")
    @ApiResponse(responseCode = "403", description = "Not a reviewer, or the transfer uses your own account")
    @ApiResponse(responseCode = "404", description = "Unknown transfer")
    @ApiResponse(responseCode = "409", description = "Transfer is not held")
    @PostMapping("/{transferId}/reject")
    TransferResponse reject(Principal reviewer, @PathVariable("transferId") UUID transferId) {
        return transferService.reject(reviewer.getName(), transferId);
    }
}
