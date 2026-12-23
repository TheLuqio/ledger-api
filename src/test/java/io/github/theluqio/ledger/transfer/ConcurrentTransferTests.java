package io.github.theluqio.ledger.transfer;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import io.github.theluqio.ledger.account.AccountService;
import io.github.theluqio.ledger.account.InsufficientFundsException;

/**
 * Fires many transfers at the same moment and checks that no money is lost, created or
 * overdrawn. Races do not show up every time, so each scenario runs 10 times.
 */
@SpringBootTest
@ActiveProfiles("test")
@Timeout(value = 60, unit = TimeUnit.SECONDS, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class ConcurrentTransferTests {

    private static final int TRANSFERS = 200;
    private static final String ADA = "ada";

    @Autowired
    private TransferService transferService;

    @Autowired
    private AccountService accountService;

    @Autowired
    private JdbcTemplate jdbc;

    @RepeatedTest(10)
    void randomTransfersBetweenFiveAccountsKeepEveryBalanceCorrect() {
        List<UUID> accounts = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            accounts.add(accountWith(1_000));
        }
        // Amounts are high compared to the balances, so some transfers must be refused.
        Random random = new Random();
        List<Callable<TransferResponse>> transfers = new ArrayList<>();
        for (int i = 0; i < TRANSFERS; i++) {
            int from = random.nextInt(5);
            int to = (from + 1 + random.nextInt(4)) % 5;
            transfers.add(transfer(accounts.get(from), accounts.get(to), 1 + random.nextInt(600)));
        }

        int completed = runAtTheSameTime(transfers);

        assertThat(completed).isPositive();
        assertThat(accounts).allSatisfy(id -> assertThat(balance(id)).isNotNegative());
        assertThat(accounts.stream().mapToLong(this::balance).sum()).isEqualTo(5_000);
        assertThat(completedTransfersFrom(accounts)).isEqualTo(completed);
        assertLedgerIsConsistent();
    }

    @RepeatedTest(10)
    void oppositeTransfersDoNotDeadlock() {
        UUID one = accountWith(TRANSFERS);
        UUID other = accountWith(TRANSFERS);
        List<Callable<TransferResponse>> transfers = new ArrayList<>();
        for (int i = 0; i < TRANSFERS; i++) {
            transfers.add(i % 2 == 0 ? transfer(one, other, 1) : transfer(other, one, 1));
        }

        int completed = runAtTheSameTime(transfers);

        assertThat(completed).isEqualTo(TRANSFERS);
        assertThat(balance(one)).isEqualTo(TRANSFERS);
        assertThat(balance(other)).isEqualTo(TRANSFERS);
        assertLedgerIsConsistent();
    }

    @RepeatedTest(10)
    void anAccountCannotBeOverdrawnByManyTransfersAtOnce() {
        UUID from = accountWith(1_000);
        UUID to = accountWith(1);
        List<Callable<TransferResponse>> transfers = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            transfers.add(transfer(from, to, 100));
        }

        int completed = runAtTheSameTime(transfers);

        assertThat(completed).as("only 10 transfers of 100 fit into 1000").isEqualTo(10);
        assertThat(balance(from)).isZero();
        assertThat(balance(to)).isEqualTo(1_001);
        assertLedgerIsConsistent();
    }

    /** Returns how many completed. Insufficient funds is a valid outcome, any other error fails the test. */
    private int runAtTheSameTime(List<Callable<TransferResponse>> transfers) {
        CountDownLatch ready = new CountDownLatch(transfers.size());
        CountDownLatch start = new CountDownLatch(1);
        int completed = 0;
        try (ExecutorService executor = Executors.newFixedThreadPool(transfers.size())) {
            List<Future<TransferResponse>> results = new ArrayList<>();
            for (Callable<TransferResponse> transfer : transfers) {
                results.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return transfer.call();
                }));
            }
            ready.await();
            start.countDown();
            for (Future<TransferResponse> result : results) {
                try {
                    result.get();
                    completed++;
                } catch (ExecutionException ex) {
                    assertThat(ex.getCause()).isInstanceOf(InsufficientFundsException.class);
                }
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for transfers", ex);
        }
        return completed;
    }

    private Callable<TransferResponse> transfer(UUID from, UUID to, long amountMinor) {
        var request = new CreateTransferRequest(from, to, amountMinor, "EUR", null);
        return () -> transferService.transfer(ADA, UUID.randomUUID().toString(), request);
    }

    private UUID accountWith(long amountMinor) {
        UUID id = accountService.open(ADA, "Ada", "EUR").getId();
        transferService.deposit("tom", UUID.randomUUID().toString(), id, new DepositRequest(amountMinor, null));
        return id;
    }

    private long balance(UUID id) {
        return accountService.get(ADA, id).getBalanceMinor();
    }

    private long completedTransfersFrom(List<UUID> accounts) {
        return accounts.stream().mapToLong(id -> jdbc.queryForObject(
                "SELECT count(*) FROM transfers WHERE from_account_id = ?", Long.class, id)).sum();
    }

    private void assertLedgerIsConsistent() {
        Long wrongBalances = jdbc.queryForObject("""
                SELECT count(*) FROM accounts a WHERE a.balance_minor <> (
                    SELECT coalesce(sum(CASE e.direction WHEN 'CREDIT' THEN e.amount_minor
                                                         ELSE -e.amount_minor END), 0)
                    FROM ledger_entries e WHERE e.account_id = a.id)""", Long.class);
        assertThat(wrongBalances).as("accounts whose balance differs from their entries").isZero();
        assertThat(jdbc.queryForObject("SELECT sum(balance_minor) FROM accounts", Long.class))
                .as("sum of all balances").isZero();
    }
}
