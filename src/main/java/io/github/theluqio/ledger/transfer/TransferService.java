package io.github.theluqio.ledger.transfer;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.theluqio.ledger.account.Account;
import io.github.theluqio.ledger.account.AccountNotFoundException;
import io.github.theluqio.ledger.account.AccountService;
import io.github.theluqio.ledger.account.AccountType;
import io.github.theluqio.ledger.idempotency.IdempotencyService;
import io.github.theluqio.ledger.ledger.LedgerEntry;
import io.github.theluqio.ledger.ledger.LedgerService;

/** Moves money. Each public write method is one database transaction: all of it happens or none. */
@Service
public class TransferService {

    private final TransferRepository transfers;
    private final AccountService accountService;
    private final LedgerService ledgerService;
    private final IdempotencyService idempotencyService;
    private final Clock clock;

    TransferService(TransferRepository transfers, AccountService accountService, LedgerService ledgerService,
            IdempotencyService idempotencyService, Clock clock) {
        this.transfers = transfers;
        this.accountService = accountService;
        this.ledgerService = ledgerService;
        this.idempotencyService = idempotencyService;
        this.clock = clock;
    }

    @Transactional
    public TransferResponse transfer(String idempotencyKey, CreateTransferRequest request) {
        return once(idempotencyKey, "transfer", request, () -> transfer(request));
    }

    /** A deposit is a transfer from the system funding account, so it is double-entry too. */
    @Transactional
    public TransferResponse deposit(String idempotencyKey, UUID accountId, DepositRequest request) {
        return once(idempotencyKey, "deposit " + accountId, request, () -> deposit(accountId, request));
    }

    @Transactional(readOnly = true)
    public TransferResponse get(UUID id) {
        Transfer transfer = transfers.findById(id).orElseThrow(() -> new TransferNotFoundException(id));
        return TransferResponse.from(transfer, ledgerService.findByTransfer(id));
    }

    /** Moves the money the first time a key is seen. After that, returns the same transfer again. */
    private TransferResponse once(String key, String operation, Object request, Supplier<TransferResponse> action) {
        var earlier = idempotencyService.claim(key, operation, request);
        if (earlier.isPresent()) {
            return get(earlier.get());
        }
        TransferResponse created = action.get();
        idempotencyService.complete(key, created.id());
        return created;
    }

    private TransferResponse transfer(CreateTransferRequest request) {
        if (request.fromAccountId().equals(request.toAccountId())) {
            throw new SameAccountTransferException();
        }
        var locked = accountService.lockBoth(request.fromAccountId(), request.toAccountId());
        Account from = locked.get(request.fromAccountId());
        Account to = locked.get(request.toAccountId());
        requireCustomer(from);
        requireCustomer(to);
        return move(from, to, request.amountMinor(), request.currency(), request.reference());
    }

    private TransferResponse deposit(UUID accountId, DepositRequest request) {
        UUID fundingId = accountService.getFundingAccountIdFor(accountId);
        var locked = accountService.lockBoth(fundingId, accountId);
        Account to = locked.get(accountId);
        return move(locked.get(fundingId), to, request.amountMinor(), to.getCurrency(), request.reference());
    }

    private TransferResponse move(Account from, Account to, long amountMinor, String currency, String reference) {
        from.requireActive();
        to.requireActive();
        if (!from.getCurrency().equals(currency) || !to.getCurrency().equals(currency)) {
            throw new CurrencyMismatchException(currency);
        }
        from.withdraw(amountMinor);
        to.deposit(amountMinor);

        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        // Flush first: the ledger entries reference this row.
        Transfer transfer = transfers.saveAndFlush(
                new Transfer(from.getId(), to.getId(), amountMinor, currency, reference, now));
        List<LedgerEntry> entries = ledgerService.record(
                transfer.getId(), from.getId(), to.getId(), amountMinor, now);
        return TransferResponse.from(transfer, entries);
    }

    private static void requireCustomer(Account account) {
        if (account.getType() != AccountType.CUSTOMER) {
            throw new AccountNotFoundException(account.getId());
        }
    }
}
