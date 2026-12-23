package io.github.theluqio.ledger.fraud;

import static io.github.theluqio.ledger.TestLogin.ADA;
import static io.github.theluqio.ledger.TestLogin.OMAR;
import static io.github.theluqio.ledger.TestLogin.RITA;
import static io.github.theluqio.ledger.TestLogin.TOM;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.context.WebApplicationContext;

import io.github.theluqio.ledger.TestLogin;

/** Runs with the default limits from application.yml against a real PostgreSQL. */
@SpringBootTest(properties = "ledger.fraud.enabled=true")
@ActiveProfiles("test")
@Import(TestLogin.class)
class FraudApiTests {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbc;

    private MockMvcTester mvc;
    private String from;
    private String to;

    @BeforeEach
    void setUp() {
        mvc = TestLogin.mvc(context);
        from = openAccount(ADA);
        to = openAccount(ADA);
        assertThat(post(TOM, "/api/v1/accounts/" + from + "/deposits", "{\"amountMinor\": 500000}")).hasStatus(201);
    }

    @AfterEach
    void ledgerIsConsistent() {
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM accounts a WHERE a.balance_minor <> (
                    SELECT coalesce(sum(CASE e.direction WHEN 'CREDIT' THEN e.amount_minor
                                                         ELSE -e.amount_minor END), 0)
                    FROM ledger_entries e WHERE e.account_id = a.id)""", Long.class)).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM transfers t WHERE
                    (SELECT count(*) FROM ledger_entries e WHERE e.transfer_id = t.id)
                    <> CASE t.status WHEN 'COMPLETED' THEN 2 ELSE 0 END""", Long.class)).isZero();
    }

    @Test
    void anOrdinaryTransferCompletes() {
        assertThat(status(transfer(1_000))).isEqualTo("COMPLETED");
        assertThat(balance(to)).isEqualTo(1_000);
    }

    @Test
    void aSuspiciousTransferIsHeldAndMovesNoMoney() throws Exception {
        MvcTestResult held = transfer(100_000);

        assertThat(held).hasStatus(201);
        assertThat(status(held)).isEqualTo("HELD");
        assertThat(held).bodyJson().extractingPath("$.entries").asArray().isEmpty();
        assertThat(held.getResponse().getContentAsString()).as("reasons stay internal").doesNotContain("NEW_RECIPIENT");
        assertThat(balance(from)).isEqualTo(500_000);
        assertThat(balance(to)).isZero();
        assertThat(reasons(id(held))).containsExactly("NEW_RECIPIENT");
    }

    @Test
    void approvingMovesTheMoneyAndClosesTheReview() {
        String id = id(transfer(100_000));

        MvcTestResult approved = post(RITA, "/api/v1/reviews/" + id + "/approve", "");

        assertThat(approved).hasStatus(200);
        assertThat(status(approved)).isEqualTo("COMPLETED");
        assertThat(approved).bodyJson().extractingPath("$.entries.length()").isEqualTo(2);
        assertThat(balance(from)).isEqualTo(400_000);
        assertThat(balance(to)).isEqualTo(100_000);
        assertThat(status(get(ADA, "/api/v1/transfers/" + id))).isEqualTo("COMPLETED");
        assertThat(reasons(id)).isEmpty();
    }

    @Test
    void rejectingMovesNoMoneyAndIsFinal() {
        String id = id(transfer(100_000));

        assertThat(status(post(RITA, "/api/v1/reviews/" + id + "/reject", ""))).isEqualTo("REJECTED");

        assertProblem(post(RITA, "/api/v1/reviews/" + id + "/approve", ""), 409, "transfer-not-held");
        assertThat(balance(from)).isEqualTo(500_000);
        assertThat(reasons(id)).isEmpty();
    }

    @Test
    void approvalChecksTheFundsAgain() {
        List<String> held = List.of(id(transfer(300_000)), id(transfer(300_000)));

        assertThat(post(RITA, "/api/v1/reviews/" + held.get(0) + "/approve", "")).hasStatus(200);
        assertProblem(post(RITA, "/api/v1/reviews/" + held.get(1) + "/approve", ""), 422, "insufficient-funds");

        assertThat(status(get(ADA, "/api/v1/transfers/" + held.get(1)))).as("can be decided later").isEqualTo("HELD");
        assertThat(balance(from)).isEqualTo(200_000);
    }

    @Test
    void recordsWhoDecided() {
        String approved = id(transfer(100_000));
        String rejected = id(transfer(100_000));

        assertThat(post(RITA, "/api/v1/reviews/" + approved + "/approve", "")).hasStatus(200);
        assertThat(post(OMAR, "/api/v1/reviews/" + rejected + "/reject", "")).hasStatus(200);

        assertThat(decidedBy(approved)).isEqualTo("rita");
        assertThat(decidedBy(rejected)).isEqualTo("omar");
    }

    @Test
    void aReviewerCannotDecideOnATransferTheySent() {
        String own = openAccount(OMAR);
        assertThat(post(TOM, "/api/v1/accounts/" + own + "/deposits", "{\"amountMinor\": 100000}")).hasStatus(201);

        onlyAnotherReviewerCanDecide(id(transfer(OMAR, own, to, 100_000)));
        assertThat(balance(to)).isEqualTo(100_000);
    }

    @Test
    void aReviewerCannotDecideOnATransferToThemselves() {
        onlyAnotherReviewerCanDecide(id(transfer(ADA, from, openAccount(OMAR), 100_000)));
        assertThat(balance(from)).isEqualTo(400_000);
    }

    private void onlyAnotherReviewerCanDecide(String id) {
        assertProblem(post(OMAR, "/api/v1/reviews/" + id + "/approve", ""), 403, "own-transfer-review");
        assertProblem(post(OMAR, "/api/v1/reviews/" + id + "/reject", ""), 403, "own-transfer-review");
        assertThat(decidedBy(id)).isNull();

        assertThat(post(RITA, "/api/v1/reviews/" + id + "/approve", "")).hasStatus(200);
    }

    private String decidedBy(String transferId) {
        return jdbc.queryForObject("SELECT decided_by FROM transfers WHERE id = ?", String.class,
                UUID.fromString(transferId));
    }

    @Test
    void returns404ForAnUnknownTransfer() {
        assertProblem(post(RITA, "/api/v1/reviews/" + UUID.randomUUID() + "/approve", ""), 404, "transfer-not-found");
        assertProblem(post(RITA, "/api/v1/reviews/" + UUID.randomUUID() + "/reject", ""), 404, "transfer-not-found");
    }

    @Test
    void anUnusualAmountIsHeld() {
        for (int i = 0; i < 3; i++) {
            assertThat(status(transfer(100))).isEqualTo("COMPLETED");
        }

        assertThat(reasons(id(transfer(1_001)))).containsExactly("UNUSUAL_AMOUNT");
    }

    @Test
    void oldTransfersDoNotCountTowardsTheTimeLimit() {
        for (int i = 0; i < 5; i++) {
            transfer(100);
        }
        jdbc.update("UPDATE transfers SET created_at = created_at - interval '61 seconds' WHERE from_account_id = ?",
                UUID.fromString(from));

        assertThat(status(transfer(100))).isEqualTo("COMPLETED");
    }

    @Test
    void transfersAtTheSameTimeCannotPassTheLimitTogether() throws Exception {
        List<MvcTestResult> results = atTheSameTime(20, () -> transfer(100));

        assertThat(results).filteredOn(result -> status(result).equals("COMPLETED")).hasSize(5);
        assertThat(results).filteredOn(result -> status(result).equals("HELD")).hasSize(15);
        assertThat(balance(to)).isEqualTo(500);
    }

    @Test
    void approvalsAtTheSameTimeMoveTheMoneyOnce() throws Exception {
        String id = id(transfer(100_000));

        List<MvcTestResult> results = atTheSameTime(8, () -> post(RITA, "/api/v1/reviews/" + id + "/approve", ""));

        assertThat(results).filteredOn(result -> result.getResponse().getStatus() == 200).hasSize(1);
        assertThat(results).filteredOn(result -> result.getResponse().getStatus() == 409).hasSize(7);
        assertThat(balance(to)).isEqualTo(100_000);
    }

    private static List<MvcTestResult> atTheSameTime(int times, Callable<MvcTestResult> request) throws Exception {
        List<MvcTestResult> results = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(times)) {
            for (var future : executor.invokeAll(Collections.nCopies(times, request))) {
                results.add(future.get());
            }
        }
        return results;
    }

    /** Reasons shown for one transfer in the review list, empty if it is not listed. */
    private List<String> reasons(String transferId) {
        for (int page = 0; ; page++) {
            MvcTestResult result = get(RITA, "/api/v1/reviews?size=100&page=" + page);
            assertThat(result).hasStatus(200);
            List<String> found = read(result, "$.items[?(@.transferId == '" + transferId + "')].reasons[*].rule");
            int pages = read(result, "$.totalPages");
            if (!found.isEmpty() || page + 1 >= pages) {
                return found;
            }
        }
    }

    private String openAccount(String user) {
        return id(post(user, "/api/v1/accounts", "{\"ownerName\": \"Ada\", \"currency\": \"EUR\"}"));
    }

    private MvcTestResult transfer(long amountMinor) {
        return transfer(ADA, from, to, amountMinor);
    }

    private MvcTestResult transfer(String user, String from, String to, long amountMinor) {
        return post(user, "/api/v1/transfers", """
                {"fromAccountId": "%s", "toAccountId": "%s", "amountMinor": %d, "currency": "EUR"}"""
                .formatted(from, to, amountMinor));
    }

    private long balance(String account) {
        Number balance = read(get(ADA, "/api/v1/accounts/" + account), "$.balanceMinor");
        return balance.longValue();
    }

    private MvcTestResult get(String user, String path) {
        return mvc.get().uri(path).header("Authorization", user).exchange();
    }

    private MvcTestResult post(String user, String path, String body) {
        return mvc.post().uri(path).header("Authorization", user)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private static String id(MvcTestResult result) {
        return read(result, "$.id");
    }

    private static String status(MvcTestResult result) {
        return read(result, "$.status");
    }

    private static <T> T read(MvcTestResult result, String path) {
        return JsonPath.read(new String(result.getResponse().getContentAsByteArray()), path);
    }

    private static void assertProblem(MvcTestResult result, int status, String type) {
        assertThat(result).hasStatus(status);
        assertThat(result).bodyJson().extractingPath("$.type").isEqualTo("/problems/" + type);
    }
}
