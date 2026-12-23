package io.github.theluqio.ledger.transfer;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "transfers")
public class Transfer implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID fromAccountId;

    @Column(nullable = false)
    private UUID toAccountId;

    @Column(nullable = false)
    private long amountMinor;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransferStatus status;

    @Column(length = 140)
    private String reference;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant decidedAt;

    /** Subject of the reviewer's login token. */
    private String decidedBy;

    /** True only for a transfer created in code, so saving it is a plain INSERT. */
    @Transient
    private boolean isNew;

    protected Transfer() {
        // required by JPA
    }

    Transfer(UUID fromAccountId, UUID toAccountId, long amountMinor, String currency, String reference,
            TransferStatus status, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.amountMinor = amountMinor;
        this.currency = currency;
        this.status = status;
        this.reference = reference;
        this.createdAt = createdAt;
        this.isNew = true;
    }

    void approve(String reviewerId, Instant now) {
        decide(TransferStatus.COMPLETED, reviewerId, now);
    }

    void reject(String reviewerId, Instant now) {
        decide(TransferStatus.REJECTED, reviewerId, now);
    }

    void requireHeld() {
        if (status != TransferStatus.HELD) {
            throw new TransferNotHeldException(id, status);
        }
    }

    private void decide(TransferStatus decision, String reviewerId, Instant now) {
        requireHeld();
        status = decision;
        decidedAt = now;
        decidedBy = reviewerId;
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    public UUID getFromAccountId() {
        return fromAccountId;
    }

    public UUID getToAccountId() {
        return toAccountId;
    }

    public long getAmountMinor() {
        return amountMinor;
    }

    public String getCurrency() {
        return currency;
    }

    public TransferStatus getStatus() {
        return status;
    }

    public String getReference() {
        return reference;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
