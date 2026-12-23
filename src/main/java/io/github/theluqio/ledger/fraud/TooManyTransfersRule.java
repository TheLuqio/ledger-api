package io.github.theluqio.ledger.fraud;

import java.util.Optional;

import org.springframework.stereotype.Component;

/** Many transfers in a short time can mean that a stolen account is being emptied. */
@Component
class TooManyTransfersRule implements FraudRule {

    private final TransferHistory history;
    private final FraudProperties limits;

    TooManyTransfersRule(TransferHistory history, FraudProperties limits) {
        this.history = history;
        this.limits = limits;
    }

    @Override
    public Optional<FraudFlag> check(TransferAttempt attempt) {
        long earlier = history.countSentSince(attempt.fromAccountId(), attempt.at().minus(limits.window()));
        if (earlier < limits.maxTransfersInWindow()) {
            return Optional.empty();
        }
        return Optional.of(new FraudFlag("TOO_MANY_TRANSFERS", "More than %d transfers in %d seconds"
                .formatted(limits.maxTransfersInWindow(), limits.window().toSeconds())));
    }
}
