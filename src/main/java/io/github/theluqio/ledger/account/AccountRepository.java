package io.github.theluqio.ledger.account;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface AccountRepository extends JpaRepository<Account, UUID> {

    Optional<Account> findByIdAndType(UUID id, AccountType type);

    boolean existsByTypeAndCurrency(AccountType type, String currency);
}
