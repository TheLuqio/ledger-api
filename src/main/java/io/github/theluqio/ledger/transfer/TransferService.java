package io.github.theluqio.ledger.transfer;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.theluqio.ledger.account.Account;
import io.github.theluqio.ledger.account.AccountNotFoundException;
import io.github.theluqio.ledger.account.AccountService;
import io.github.theluqio.ledger.account.AccountType;
import io.github.theluqio.ledger.common.PageResponse;
import io.github.theluqio.ledger.fraud.FraudFlag;
import io.github.theluqio.ledger.fraud.FraudService;
import io.github.theluqio.ledger.fraud.TransferAttempt;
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
    private final FraudService fraudService;
    private final Clock clock;

    TransferService(TransferRepository transfers, AccountService accountService, LedgerService ledgerService,
            IdempotencyService idempotencyService, FraudService fraudService, Clock clock) {
        this.transfers = transfers;
        this.accountService = accountService;
        this.ledgerService = ledgerService;
        this.idempotencyService = idempotencyService;
        this.fraudService = fraudService;
        this.clock = clock;
    }

    @Transactional
    public TransferResponse transfer(String userId, String idempotencyKey, CreateTransferRequest request) {
        return once(userId, idempotencyKey, "transfer", request, () -> transfer(userId, request));
    }

    /** A deposit is a transfer from the system funding account, so it is double-entry too. */
    @Transactional
    public TransferResponse deposit(String userId, String idempotencyKey, UUID accountId, DepositRequest request) {
        return once(userId, idempotencyKey, "deposit " + accountId, request, () -> deposit(accountId, request));
    }

    /** Only for the sender and the recipient. To everyone else the transfer does not exist. */
    @Transactional(readOnly = true)
    public TransferResponse get(String userId, UUID id) {
        Transfer transfer = find(id);
        if (!isParty(userId, transfer)) {
            throw new TransferNotFoundException(id);
        }
        return withEntries(transfer);
    }

    @Transactional(readOnly = true)
    public PageResponse<ReviewResponse> findHeld(int page, int size) {
        var held = transfers.findByStatusOrderByCreatedAtAscIdAsc(TransferStatus.HELD, PageRequest.of(page, size));
        var flags = fraudService.findByTransfers(held.map(Transfer::getId).getContent());
        return PageResponse.from(held,
                transfer -> ReviewResponse.from(transfer, flags.getOrDefault(transfer.getId(), List.of())));
    }

    /** Moves the money of a held transfer. Accounts are checked again, they may have changed since. */
    @Transactional
    public TransferResponse approve(String reviewerId, UUID id) {
        Transfer transfer = lockForReview(reviewerId, id);
        var locked = accountService.lockBoth(transfer.getFromAccountId(), transfer.getToAccountId());
        Account from = locked.get(transfer.getFromAccountId());
        Account to = locked.get(transfer.getToAccountId());
        from.requireActive();
        to.requireActive();
        Instant now = now();
        transfer.approve(reviewerId, now);
        return TransferResponse.from(transfer, post(transfer, from, to, now));
    }

    @Transactional
    public TransferResponse reject(String reviewerId, UUID id) {
        Transfer transfer = lockForReview(reviewerId, id);
        transfer.reject(reviewerId, now());
        return TransferResponse.from(transfer, List.of());
    }

    /** Four-eyes principle: nobody decides on a transfer from or to one of their own accounts. */
    private Transfer lockForReview(String reviewerId, UUID id) {
        Transfer transfer = transfers.findByIdForUpdate(id).orElseThrow(() -> new TransferNotFoundException(id));
        transfer.requireHeld();
        if (isParty(reviewerId, transfer)) {
            throw new OwnTransferReviewException(id);
        }
        return transfer;
    }

    private boolean isParty(String userId, Transfer transfer) {
        return accountService.ownsOneOf(userId, Set.of(transfer.getFromAccountId(), transfer.getToAccountId()));
    }

    private Transfer find(UUID id) {
        return transfers.findById(id).orElseThrow(() -> new TransferNotFoundException(id));
    }

    private TransferResponse withEntries(Transfer transfer) {
        return TransferResponse.from(transfer, ledgerService.findByTransfer(transfer.getId()));
    }

    /** Moves the money the first time a key is seen. After that, returns the same transfer again. */
    private TransferResponse once(String userId, String key, String operation, Object request,
            Supplier<TransferResponse> action) {
        var earlier = idempotencyService.claim(userId, key, operation, request);
        if (earlier.isPresent()) {
            return withEntries(find(earlier.get()));
        }
        TransferResponse created = action.get();
        idempotencyService.complete(userId, key, created.id());
        return created;
    }

    private TransferResponse transfer(String userId, CreateTransferRequest request) {
        if (request.fromAccountId().equals(request.toAccountId())) {
            throw new SameAccountTransferException();
        }
        var locked = accountService.lockBoth(request.fromAccountId(), request.toAccountId());
        Account from = locked.get(request.fromAccountId());
        Account to = locked.get(request.toAccountId());
        from.requireOwner(userId);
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
        from.requireFunds(amountMinor);

        Instant now = now();
        // Deposits come from the bank itself, so only customer transfers are checked.
        List<FraudFlag> flags = from.getType() == AccountType.CUSTOMER
                ? fraudService.check(new TransferAttempt(from.getId(), amountMinor, to.getCreatedAt(), now))
                : List.of();
        TransferStatus status = flags.isEmpty() ? TransferStatus.COMPLETED : TransferStatus.HELD;
        // Flush first: ledger entries and fraud flags reference this row.
        Transfer transfer = transfers.saveAndFlush(
                new Transfer(from.getId(), to.getId(), amountMinor, currency, reference, status, now));
        if (status == TransferStatus.HELD) {
            fraudService.save(transfer.getId(), flags);
            return TransferResponse.from(transfer, List.of());
        }
        return TransferResponse.from(transfer, post(transfer, from, to, now));
    }

    /** The only place where money moves: both balances and both ledger entries, always together. */
    private List<LedgerEntry> post(Transfer transfer, Account from, Account to, Instant now) {
        from.withdraw(transfer.getAmountMinor());
        to.deposit(transfer.getAmountMinor());
        return ledgerService.record(transfer.getId(), from.getId(), to.getId(), transfer.getAmountMinor(), now);
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static void requireCustomer(Account account) {
        if (account.getType() != AccountType.CUSTOMER) {
            throw new AccountNotFoundException(account.getId());
        }
    }
}
