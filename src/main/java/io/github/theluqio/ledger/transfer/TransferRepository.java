package io.github.theluqio.ledger.transfer;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface TransferRepository extends JpaRepository<Transfer, UUID> {
}
