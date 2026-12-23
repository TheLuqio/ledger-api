package io.github.theluqio.ledger.fraud;

import java.math.BigDecimal;
import java.util.Optional;

import org.springframework.stereotype.Component;

/** Flags an amount far above what the account normally sends. Needs some history to judge. */
@Component
class UnusualAmountRule implements FraudRule {

    private final TransferHistory history;
    private final FraudProperties limits;

    UnusualAmountRule(TransferHistory history, FraudProperties limits) {
        this.history = history;
        this.limits = limits;
    }

    @Override
    public Optional<FraudFlag> check(TransferAttempt attempt) {
        var completed = history.completedBy(attempt.fromAccountId());
        if (completed.count() < limits.minTransfersForAverage()) {
            return Optional.empty();
        }
        // amount > factor * total / count, written without a division so nothing is rounded
        BigDecimal amountTimesCount = BigDecimal.valueOf(attempt.amountMinor())
                .multiply(BigDecimal.valueOf(completed.count()));
        BigDecimal limit = completed.totalMinor().multiply(BigDecimal.valueOf(limits.unusualAmountFactor()));
        if (amountTimesCount.compareTo(limit) <= 0) {
            return Optional.empty();
        }
        return Optional.of(new FraudFlag("UNUSUAL_AMOUNT", "More than %d times the average amount of this account"
                .formatted(limits.unusualAmountFactor())));
    }
}
