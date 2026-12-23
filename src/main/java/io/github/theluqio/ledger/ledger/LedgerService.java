package io.github.theluqio.ledger.ledger;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import io.github.theluqio.ledger.account.AccountService;

@Service
public class LedgerService {

    private final LedgerEntryRepository entries;
    private final AccountService accountService;

    LedgerService(LedgerEntryRepository entries, AccountService accountService) {
        this.entries = entries;
        this.accountService = accountService;
    }

    /** Writes the debit and the matching credit. Must run inside the transfer's transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<LedgerEntry> record(UUID transferId, UUID fromAccountId, UUID toAccountId,
            long amountMinor, Instant createdAt) {
        return entries.saveAll(List.of(
                new LedgerEntry(transferId, fromAccountId, EntryDirection.DEBIT, amountMinor, createdAt),
                new LedgerEntry(transferId, toAccountId, EntryDirection.CREDIT, amountMinor, createdAt)));
    }

    @Transactional(readOnly = true)
    public List<LedgerEntry> findByTransfer(UUID transferId) {
        return entries.findByTransferIdOrderById(transferId);
    }

    /** Entries of one of the user's accounts, newest first. */
    @Transactional(readOnly = true)
    public Page<LedgerEntry> findByAccount(String userId, UUID accountId, int page, int size) {
        accountService.get(userId, accountId);
        return entries.findByAccountIdOrderByIdDesc(accountId, PageRequest.of(page, size));
    }
}
