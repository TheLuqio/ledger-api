package io.github.theluqio.ledger.account;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Service;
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
    public Account open(String ownerName, String currency) {
        if (!accounts.existsByTypeAndCurrency(AccountType.SYSTEM, currency)) {
            throw new UnsupportedCurrencyException(currency);
        }
        // PostgreSQL stores microseconds, so truncate to return exactly what is saved.
        var createdAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
        return accounts.save(Account.openCustomerAccount(ownerName.strip(), currency, createdAt));
    }

    /** System accounts are internal, so they are reported as not found. */
    @Transactional(readOnly = true)
    public Account get(UUID id) {
        return accounts.findByIdAndType(id, AccountType.CUSTOMER)
                .orElseThrow(() -> new AccountNotFoundException(id));
    }
}
