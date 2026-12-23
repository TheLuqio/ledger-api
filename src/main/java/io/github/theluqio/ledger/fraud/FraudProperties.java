package io.github.theluqio.ledger.fraud;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Limits for the fraud rules, set under ledger.fraud in application.yml. */
@ConfigurationProperties("ledger.fraud")
public record FraudProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("5") int maxTransfersInWindow,
        @DefaultValue("60s") Duration window,
        @DefaultValue("10") int unusualAmountFactor,
        @DefaultValue("3") int minTransfersForAverage,
        @DefaultValue("24h") Duration newAccountAge,
        @DefaultValue("100000") long newAccountAmountMinor) {
}
