package io.github.theluqio.ledger.account;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "accounts")
public class Account {

    @Id
    private UUID id;

    @Column(nullable = false, length = 100)
    private String ownerName;

    /** Subject of the owner's login token. Null only for system accounts. */
    @Column(updatable = false)
    private String ownerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountType type;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountStatus status;

    /** Balance in minor units, for example cents. */
    @Column(nullable = false)
    private long balanceMinor;

    /** Null until first saved, which is how Spring Data recognises a new entity. */
    @Version
    private Long version;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected Account() {
        // required by JPA
    }

    private Account(UUID id, String ownerId, String ownerName, String currency, Instant createdAt) {
        this.id = id;
        this.ownerId = ownerId;
        this.ownerName = ownerName;
        this.type = AccountType.CUSTOMER;
        this.currency = currency;
        this.status = AccountStatus.ACTIVE;
        this.balanceMinor = 0;
        this.createdAt = createdAt;
    }

    public static Account openCustomerAccount(String ownerId, String ownerName, String currency,
            Instant createdAt) {
        return new Account(UUID.randomUUID(), ownerId, ownerName, currency, createdAt);
    }

    /** Takes money out. Only system funding accounts may go below zero. */
    public void withdraw(long amountMinor) {
        requirePositive(amountMinor);
        requireFunds(amountMinor);
        balanceMinor = Math.subtractExact(balanceMinor, amountMinor);
    }

    /** Puts money in. */
    public void deposit(long amountMinor) {
        requirePositive(amountMinor);
        balanceMinor = Math.addExact(balanceMinor, amountMinor);
    }

    public void requireFunds(long amountMinor) {
        if (type != AccountType.SYSTEM && balanceMinor < amountMinor) {
            throw new InsufficientFundsException(id);
        }
    }

    public void requireActive() {
        if (status != AccountStatus.ACTIVE) {
            throw new AccountNotActiveException(id, status);
        }
    }

    /** Reported as not found, so nobody can find out which accounts other people have. */
    public void requireOwner(String userId) {
        if (!userId.equals(ownerId)) {
            throw new AccountNotFoundException(id);
        }
    }

    private static void requirePositive(long amountMinor) {
        if (amountMinor <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
    }

    public UUID getId() {
        return id;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public AccountType getType() {
        return type;
    }

    public String getCurrency() {
        return currency;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public long getBalanceMinor() {
        return balanceMinor;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
