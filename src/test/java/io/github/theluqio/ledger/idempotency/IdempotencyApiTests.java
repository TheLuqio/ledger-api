package io.github.theluqio.ledger.idempotency;

import static io.github.theluqio.ledger.TestLogin.ADA;
import static io.github.theluqio.ledger.TestLogin.BEN;
import static io.github.theluqio.ledger.TestLogin.TOM;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collections;
import java.util.HashSet;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.context.WebApplicationContext;

import io.github.theluqio.ledger.TestLogin;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestLogin.class)
class IdempotencyApiTests {

    @Autowired
    private WebApplicationContext context;

    private MockMvcTester mvc;
    private String from;
    private String to;

    @BeforeEach
    void setUp() {
        mvc = TestLogin.mvc(context);
        from = openAccount(ADA);
        to = openAccount(ADA);
        assertThat(deposit(newKey(), from, 1000)).hasStatus(201);
    }

    @Test
    void repeatingATransferReturnsTheSameTransferAndMovesMoneyOnce() throws Exception {
        String key = newKey();

        MvcTestResult first = transfer(key, 300);
        MvcTestResult second = transfer(key, 300);

        assertThat(first).hasStatus(201);
        assertThat(second).hasStatus(201);
        assertThat(second.getResponse().getContentAsString()).isEqualTo(first.getResponse().getContentAsString());
        assertThat(balance(from)).isEqualTo(700);
        assertThat(balance(to)).isEqualTo(300);
    }

    @Test
    void repeatingADepositAddsMoneyOnce() {
        String key = newKey();

        assertThat(deposit(key, to, 50)).hasStatus(201);
        assertThat(deposit(key, to, 50)).hasStatus(201);

        assertThat(balance(to)).isEqualTo(50);
    }

    @Test
    void refusesAKeyThatWasUsedForADifferentRequest() {
        String key = newKey();
        assertThat(transfer(key, 300)).hasStatus(201);

        assertProblem(transfer(key, 301), 422, "idempotency-key-reused");
        assertThat(balance(from)).isEqualTo(700);
    }

    @Test
    void refusesTheSameDepositKeyForAnotherAccount() {
        String key = newKey();
        assertThat(deposit(key, from, 50)).hasStatus(201);

        assertProblem(deposit(key, to, 50), 422, "idempotency-key-reused");
    }

    @Test
    void twoUsersCanUseTheSameKey() {
        String key = newKey();
        String bensAccount = openAccount(BEN);
        assertThat(deposit(newKey(), bensAccount, 1000)).hasStatus(201);

        MvcTestResult adas = transfer(key, 300);
        MvcTestResult bens = transfer(BEN, key, bensAccount, 200);

        assertThat(adas).hasStatus(201);
        assertThat(bens).hasStatus(201);
        assertThat(idOf(bens)).isNotEqualTo(idOf(adas));
        assertThat(balance(from)).isEqualTo(700);
        assertThat(balance(to)).isEqualTo(500);
    }

    @Test
    void refusesAMissingBlankOrTooLongKey() {
        assertProblem(transfer(null, 300), 400, "invalid-idempotency-key");
        assertProblem(transfer(" ", 300), 400, "invalid-idempotency-key");
        assertProblem(transfer("k".repeat(256), 300), 400, "invalid-idempotency-key");
        assertThat(balance(from)).isEqualTo(1000);
    }

    @Test
    void aRefusedTransferCanBeRetriedWithTheSameKey() {
        String key = newKey();
        assertProblem(transfer(key, 1500), 422, "insufficient-funds");
        assertThat(deposit(newKey(), from, 500)).hasStatus(201);

        assertThat(transfer(key, 1500)).hasStatus(201);
        assertThat(balance(from)).isZero();
    }

    @Test
    void identicalRequestsAtTheSameTimeMoveMoneyOnce() throws Exception {
        String key = newKey();
        Callable<MvcTestResult> request = () -> transfer(key, 300);

        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            var ids = new HashSet<String>();
            for (Future<MvcTestResult> future : executor.invokeAll(Collections.nCopies(8, request))) {
                assertThat(future.get()).hasStatus(201);
                ids.add(read(future.get(), "$.id"));
            }
            assertThat(ids).hasSize(1);
        }
        assertThat(balance(from)).isEqualTo(700);
        assertThat(balance(to)).isEqualTo(300);
    }

    private static String idOf(MvcTestResult result) {
        return read(result, "$.id");
    }

    private static String newKey() {
        return UUID.randomUUID().toString();
    }

    private String openAccount(String user) {
        return read(post(user, null, "/api/v1/accounts", """
                {"ownerName": "Ada", "currency": "EUR"}"""), "$.id");
    }

    private MvcTestResult deposit(String key, String account, long amountMinor) {
        return post(TOM, key, "/api/v1/accounts/" + account + "/deposits", """
                {"amountMinor": %d}""".formatted(amountMinor));
    }

    private MvcTestResult transfer(String key, long amountMinor) {
        return transfer(ADA, key, from, amountMinor);
    }

    private MvcTestResult transfer(String user, String key, String from, long amountMinor) {
        return post(user, key, "/api/v1/transfers", """
                {"fromAccountId": "%s", "toAccountId": "%s", "amountMinor": %d, "currency": "EUR"}"""
                .formatted(from, to, amountMinor));
    }

    private long balance(String account) {
        Number balance = read(mvc.get().uri("/api/v1/accounts/" + account)
                .header("Authorization", ADA).exchange(), "$.balanceMinor");
        return balance.longValue();
    }

    private MvcTestResult post(String user, String key, String path, String body) {
        var request = mvc.post().uri(path).header("Authorization", user)
                .contentType(MediaType.APPLICATION_JSON).content(body);
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        return request.exchange();
    }

    private static <T> T read(MvcTestResult result, String path) {
        return JsonPath.read(new String(result.getResponse().getContentAsByteArray()), path);
    }

    private static void assertProblem(MvcTestResult result, int status, String type) {
        assertThat(result).hasStatus(status);
        assertThat(result).bodyJson().extractingPath("$.type").isEqualTo("/problems/" + type);
    }
}
