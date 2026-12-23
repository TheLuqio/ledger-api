package io.github.theluqio.ledger.account;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface AccountRepository extends JpaRepository<Account, UUID> {

    Optional<Account> findByIdAndOwnerId(UUID id, String ownerId);

    boolean existsByOwnerIdAndIdIn(String ownerId, Collection<UUID> ids);

    boolean existsByTypeAndCurrency(AccountType type, String currency);

    /** Locks the row (SELECT ... FOR UPDATE) until the transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findByIdForUpdate(@Param("id") UUID id);

    /** Reads only the id, so that no unlocked copy of the account is loaded first. */
    @Query("""
            select funding.id from Account funding, Account customer
            where customer.id = :customerId
              and customer.type = io.github.theluqio.ledger.account.AccountType.CUSTOMER
              and funding.type = io.github.theluqio.ledger.account.AccountType.SYSTEM
              and funding.currency = customer.currency""")
    Optional<UUID> findFundingAccountIdFor(@Param("customerId") UUID customerId);
}
