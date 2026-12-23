package io.github.theluqio.ledger.fraud;

import java.util.Optional;

/** One fraud check. Every Spring bean of this type is applied, so a new rule is a new class. */
interface FraudRule {

    /** Returns a flag if the transfer should be reviewed by a person. */
    Optional<FraudFlag> check(TransferAttempt attempt);
}
