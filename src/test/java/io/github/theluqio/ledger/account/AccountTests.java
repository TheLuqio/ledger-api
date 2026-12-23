package io.github.theluqio.ledger.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AccountTests {

    private final Account account = Account.openCustomerAccount("ada-id", "Ada", "EUR", Instant.EPOCH);

    @Test
    void canSpendTheWholeBalance() {
        account.deposit(100);
        account.withdraw(100);

        assertThat(account.getBalanceMinor()).isZero();
    }

    @Test
    void cannotSpendMoreThanTheBalance() {
        account.deposit(100);

        assertThatThrownBy(() -> account.withdraw(101)).isInstanceOf(InsufficientFundsException.class);
        assertThat(account.getBalanceMinor()).isEqualTo(100);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void refusesAmountsThatAreNotPositive(long amount) {
        assertThatThrownBy(() -> account.deposit(amount)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> account.withdraw(amount)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void onlyTheOwnerMayUseIt() {
        account.requireOwner("ada-id");

        assertThatThrownBy(() -> account.requireOwner("ben-id")).isInstanceOf(AccountNotFoundException.class);
    }

    @Test
    void failsInsteadOfOverflowing() {
        account.deposit(Long.MAX_VALUE);

        assertThatThrownBy(() -> account.deposit(1)).isInstanceOf(ArithmeticException.class);
    }
}
