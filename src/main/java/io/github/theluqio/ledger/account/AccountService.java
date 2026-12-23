package io.github.theluqio.ledger.account;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final AccountRepository accounts;
    private final Clock clock;

    AccountService(AccountRepository accounts, Clock clock) {
        this.accounts = accounts;
        this.clock = clock;
    }

    @Transactional
    public Account open(String userId, String ownerName, String currency) {
        if (!accounts.existsByTypeAndCurrency(AccountType.SYSTEM, currency)) {
            throw new UnsupportedCurrencyException(currency);
        }
        // PostgreSQL stores microseconds, so truncate to return exactly what is saved.
        var createdAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
        return accounts.save(Account.openCustomerAccount(userId, ownerName.strip(), currency, createdAt));
    }

    /** Accounts of other users and system accounts are reported as not found. */
    @Transactional(readOnly = true)
    public Account get(String userId, UUID id) {
        return accounts.findByIdAndOwnerId(id, userId)
                .orElseThrow(() -> new AccountNotFoundException(id));
    }

    @Transactional(readOnly = true)
    public boolean ownsOneOf(String userId, Set<UUID> accountIds) {
        return accounts.existsByOwnerIdAndIdIn(userId, accountIds);
    }

    @Transactional(readOnly = true)
    public UUID getFundingAccountIdFor(UUID customerId) {
        return accounts.findFundingAccountIdFor(customerId)
                .orElseThrow(() -> new AccountNotFoundException(customerId));
    }

    /**
     * Locks two accounts, always the lower id first. Two opposite transfers between the
     * same accounts therefore wait for each other instead of deadlocking.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Map<UUID, Account> lockBoth(UUID one, UUID other) {
        boolean oneFirst = one.compareTo(other) < 0;
        Account first = lock(oneFirst ? one : other);
        Account second = lock(oneFirst ? other : one);
        return Map.of(first.getId(), first, second.getId(), second);
    }

    private Account lock(UUID id) {
        return accounts.findByIdForUpdate(id).orElseThrow(() -> new AccountNotFoundException(id));
    }
}
