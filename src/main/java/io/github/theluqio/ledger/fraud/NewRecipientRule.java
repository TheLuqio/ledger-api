package io.github.theluqio.ledger.fraud;

import java.util.Optional;

import org.springframework.stereotype.Component;

/** Fraudsters often collect money in accounts they have just opened. */
@Component
class NewRecipientRule implements FraudRule {

    private final FraudProperties limits;

    NewRecipientRule(FraudProperties limits) {
        this.limits = limits;
    }

    @Override
    public Optional<FraudFlag> check(TransferAttempt attempt) {
        boolean isNew = attempt.recipientOpenedAt().isAfter(attempt.at().minus(limits.newAccountAge()));
        if (!isNew || attempt.amountMinor() < limits.newAccountAmountMinor()) {
            return Optional.empty();
        }
        return Optional.of(new FraudFlag("NEW_RECIPIENT", "Large transfer to an account opened less than %d hours ago"
                .formatted(limits.newAccountAge().toHours())));
    }
}
