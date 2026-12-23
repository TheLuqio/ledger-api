package io.github.theluqio.ledger.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class AccountServiceTests {

    private final AccountRepository accounts = mock(AccountRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2027-01-04T09:00:00.123456789Z"), ZoneOffset.UTC);
    private final AccountService service = new AccountService(accounts, clock);

    @Test
    void opensAnActiveCustomerAccountWithZeroBalance() {
        when(accounts.existsByTypeAndCurrency(AccountType.SYSTEM, "EUR")).thenReturn(true);
        when(accounts.save(any(Account.class))).thenAnswer(call -> call.getArgument(0));

        Account account = service.open("ada-id", "  Ada Lovelace ", "EUR");

        assertThat(account.getId()).isNotNull();
        assertThat(account.getOwnerName()).isEqualTo("Ada Lovelace");
        assertThat(account.getType()).isEqualTo(AccountType.CUSTOMER);
        assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(account.getBalanceMinor()).isZero();
        assertThat(account.getCreatedAt()).isEqualTo(Instant.parse("2027-01-04T09:00:00.123456Z"));
    }

    @Test
    void rejectsACurrencyWithoutAFundingAccount() {
        when(accounts.existsByTypeAndCurrency(AccountType.SYSTEM, "JPY")).thenReturn(false);

        assertThatThrownBy(() -> service.open("ada-id", "Ada Lovelace", "JPY"))
                .isInstanceOf(UnsupportedCurrencyException.class)
                .hasMessageContaining("JPY");
        verify(accounts, never()).save(any());
    }

    @Test
    void throwsWhenTheAccountDoesNotExist() {
        UUID id = UUID.randomUUID();
        when(accounts.findByIdAndOwnerId(id, "ada-id")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get("ada-id", id))
                .isInstanceOf(AccountNotFoundException.class)
                .hasMessageContaining(id.toString());
    }
}
