package io.github.theluqio.ledger.fraud;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.theluqio.ledger.fraud.TransferHistory.CompletedTransfers;

/** Checks each rule just below and just above its limit. */
class FraudRuleTests {

    private static final Instant NOW = Instant.parse("2027-01-04T12:00:00Z");
    private static final UUID SENDER = UUID.randomUUID();

    private final TransferHistory history = mock(TransferHistory.class);
    private final FraudProperties limits = new FraudProperties(
            true, 5, Duration.ofSeconds(60), 10, 3, Duration.ofHours(24), 100_000);

    @ParameterizedTest
    @CsvSource({"4, false", "5, true", "6, true"})
    void holdsTheSixthTransferWithinAMinute(long earlier, boolean held) {
        when(history.countSentSince(SENDER, NOW.minusSeconds(60))).thenReturn(earlier);

        assertThat(new TooManyTransfersRule(history, limits).check(attempt(1, NOW)).isPresent()).isEqualTo(held);
    }

    @ParameterizedTest
    @CsvSource({
            "2, 200, 999999, false",  // not enough history
            "3, 300, 1000, false",    // exactly 10 times the average
            "3, 300, 1001, true",
            "3, 301, 1003, false",    // average 100.33, limit 1003.33
            "3, 301, 1004, true"
    })
    void holdsAmountsFarAboveTheAverage(long count, long total, long amount, boolean held) {
        when(history.completedBy(SENDER)).thenReturn(new CompletedTransfers(count, BigDecimal.valueOf(total)));

        assertThat(new UnusualAmountRule(history, limits).check(attempt(amount, NOW)).isPresent()).isEqualTo(held);
    }

    @ParameterizedTest
    @CsvSource({
            "PT23H59M, 100000, true",
            "PT24H, 100000, false",
            "PT1H, 99999, false"
    })
    void holdsLargeTransfersToNewAccounts(Duration age, long amount, boolean held) {
        assertThat(new NewRecipientRule(limits).check(attempt(amount, NOW.minus(age))).isPresent()).isEqualTo(held);
    }

    @Test
    void explainsWhyATransferIsHeld() {
        assertThat(new NewRecipientRule(limits).check(attempt(100_000, NOW))).contains(new FraudFlag(
                "NEW_RECIPIENT", "Large transfer to an account opened less than 24 hours ago"));
    }

    private static TransferAttempt attempt(long amountMinor, Instant recipientOpenedAt) {
        return new TransferAttempt(SENDER, amountMinor, recipientOpenedAt, NOW);
    }
}
