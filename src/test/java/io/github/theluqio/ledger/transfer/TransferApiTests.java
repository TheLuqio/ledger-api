package io.github.theluqio.ledger.transfer;

import static io.github.theluqio.ledger.TestLogin.ADA;
import static io.github.theluqio.ledger.TestLogin.TOM;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.context.WebApplicationContext;

import io.github.theluqio.ledger.TestLogin;

/** Exercises deposits, transfers and the ledger against a real PostgreSQL. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestLogin.class)
class TransferApiTests {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbc;

    private MockMvcTester mvc;

    @BeforeEach
    void setUp() {
        mvc = TestLogin.mvc(context);
    }

    /** Runs after every test, including the ones where a transfer is refused. */
    @AfterEach
    void ledgerIsConsistent() {
        Long unbalancedAccounts = jdbc.queryForObject("""
                SELECT count(*) FROM accounts a WHERE a.balance_minor <> (
                    SELECT coalesce(sum(CASE e.direction WHEN 'CREDIT' THEN e.amount_minor
                                                         ELSE -e.amount_minor END), 0)
                    FROM ledger_entries e WHERE e.account_id = a.id)""", Long.class);
        assertThat(unbalancedAccounts).as("accounts whose balance differs from their entries").isZero();

        Long total = jdbc.queryForObject("SELECT sum(balance_minor) FROM accounts", Long.class);
        assertThat(total).as("sum of all balances").isZero();

        Long incomplete = jdbc.queryForObject("""
                SELECT count(*) FROM transfers t WHERE (
                    SELECT count(*) FROM ledger_entries e
                    WHERE e.transfer_id = t.id AND e.amount_minor = t.amount_minor)
                    <> CASE t.status WHEN 'COMPLETED' THEN 2 ELSE 0 END""", Long.class);
        assertThat(incomplete).as("transfers with the wrong number of entries").isZero();
    }

    @Test
    void depositRaisesTheBalance() {
        String account = openAccount("EUR");

        MvcTestResult result = deposit(account, "5000");

        assertThat(result).hasStatus(201);
        assertThat(result).bodyJson().extractingPath("$.currency").isEqualTo("EUR");
        assertThat(result).bodyJson().extractingPath("$.entries.length()").isEqualTo(2);
        assertThat(balance(account)).isEqualTo(5000);
    }

    @Test
    void transferMovesMoneyAndWritesOneDebitAndOneCredit() {
        String from = fundedAccount(5000);
        String to = openAccount("EUR");

        MvcTestResult created = transfer(from, to, "1050", "EUR");

        assertThat(created).hasStatus(201);
        assertThat(balance(from)).isEqualTo(3950);
        assertThat(balance(to)).isEqualTo(1050);

        MvcTestResult found = get(created.getResponse().getHeader("Location"));
        assertThat(found).hasStatus(200);
        assertThat(found).bodyJson().extractingPath("$.status").isEqualTo("COMPLETED");
        assertThat(found).bodyJson().extractingPath("$.reference").isEqualTo("Rent");
        assertThat(found).bodyJson().extractingPath("$.entries.length()").isEqualTo(2);
        assertThat(found).bodyJson().extractingPath("$.entries[0].direction").isEqualTo("DEBIT");
        assertThat(found).bodyJson().extractingPath("$.entries[0].accountId").isEqualTo(from);
        assertThat(found).bodyJson().extractingPath("$.entries[1].direction").isEqualTo("CREDIT");
        assertThat(found).bodyJson().extractingPath("$.entries[1].accountId").isEqualTo(to);
    }

    @Test
    void refusesATransferWithoutEnoughMoney() {
        String from = fundedAccount(100);
        String to = openAccount("EUR");

        assertProblem(transfer(from, to, "101", "EUR"), 422, "insufficient-funds");
        assertThat(balance(from)).isEqualTo(100);
        assertThat(balance(to)).isZero();
    }

    @Test
    void refusesAccountsInDifferentCurrencies() {
        assertProblem(transfer(fundedAccount(100), openAccount("USD"), "50", "EUR"), 422, "currency-mismatch");
    }

    @Test
    void refusesATransferInAnotherCurrencyThanTheAccounts() {
        assertProblem(transfer(fundedAccount(100), openAccount("EUR"), "50", "USD"), 422, "currency-mismatch");
    }

    @Test
    void refusesATransferToTheSameAccount() {
        String account = fundedAccount(100);

        assertProblem(transfer(account, account, "50", "EUR"), 400, "same-account-transfer");
    }

    @ParameterizedTest
    @ValueSource(strings = {"FROZEN", "CLOSED"})
    void refusesInactiveAccountsOnBothSides(String status) {
        String active = fundedAccount(100);
        String inactive = fundedAccount(100);
        jdbc.update("UPDATE accounts SET status = ? WHERE id = ?", status, UUID.fromString(inactive));

        assertProblem(transfer(inactive, active, "50", "EUR"), 409, "account-not-active");
        assertProblem(transfer(active, inactive, "50", "EUR"), 409, "account-not-active");
        assertProblem(deposit(inactive, "50"), 409, "account-not-active");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "100000000001", "null"})
    void refusesInvalidAmounts(String amount) {
        String from = fundedAccount(100);

        assertProblem(transfer(from, openAccount("EUR"), amount, "EUR"), 400, "invalid-request");
        assertProblem(deposit(from, amount), 400, "invalid-request");
    }

    @Test
    void refusesAnAmountWithDecimalsInsteadOfRoundingIt() {
        String account = openAccount("EUR");

        assertThat(deposit(account, "10.5")).hasStatus(400);
        assertThat(balance(account)).isZero();
    }

    @Test
    void returns404ForUnknownAccountsAndTransfers() {
        String unknown = UUID.randomUUID().toString();
        String known = fundedAccount(100);

        assertProblem(transfer(known, unknown, "50", "EUR"), 404, "account-not-found");
        assertProblem(transfer(unknown, known, "50", "EUR"), 404, "account-not-found");
        assertProblem(deposit(unknown, "50"), 404, "account-not-found");
        assertProblem(get("/api/v1/transfers/" + unknown), 404, "transfer-not-found");
        assertProblem(get("/api/v1/accounts/" + unknown + "/entries"), 404, "account-not-found");
    }

    @Test
    void systemAccountsCannotBeUsedInTransfers() {
        String system = jdbc.queryForObject(
                "SELECT id FROM accounts WHERE type = 'SYSTEM' AND currency = 'EUR'", UUID.class).toString();

        assertProblem(transfer(system, openAccount("EUR"), "50", "EUR"), 404, "account-not-found");
        assertProblem(deposit(system, "50"), 404, "account-not-found");
    }

    @Test
    void listsEntriesNewestFirstInPages() {
        String account = openAccount("EUR");
        deposit(account, "1");
        deposit(account, "2");
        deposit(account, "3");

        MvcTestResult first = get("/api/v1/accounts/" + account + "/entries?size=2");
        assertThat(first).bodyJson().extractingPath("$.items[*].amountMinor").asArray().containsExactly(3, 2);
        assertThat(first).bodyJson().extractingPath("$.totalItems").isEqualTo(3);
        assertThat(first).bodyJson().extractingPath("$.totalPages").isEqualTo(2);

        MvcTestResult second = get("/api/v1/accounts/" + account + "/entries?size=2&page=1");
        assertThat(second).bodyJson().extractingPath("$.items[*].amountMinor").asArray().containsExactly(1);
        assertThat(get("/api/v1/accounts/" + account + "/entries?size=101")).hasStatus(400);
    }

    @Test
    void ledgerEntriesCannotBeChangedOrDeleted() {
        UUID account = UUID.fromString(fundedAccount(100));

        assertThatThrownBy(() -> jdbc.update(
                "UPDATE ledger_entries SET amount_minor = 1 WHERE account_id = ?", account))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM ledger_entries WHERE account_id = ?", account))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
    }

    private String fundedAccount(long amountMinor) {
        String account = openAccount("EUR");
        assertThat(deposit(account, Long.toString(amountMinor))).hasStatus(201);
        return account;
    }

    private String openAccount(String currency) {
        MvcTestResult result = post(ADA, "/api/v1/accounts", """
                {"ownerName": "Ada", "currency": "%s"}""".formatted(currency));
        assertThat(result).hasStatus(201);
        return read(result, "$.id");
    }

    private MvcTestResult deposit(String account, String amountMinor) {
        return post(TOM, "/api/v1/accounts/" + account + "/deposits", """
                {"amountMinor": %s}""".formatted(amountMinor));
    }

    private MvcTestResult transfer(String from, String to, String amountMinor, String currency) {
        return post(ADA, "/api/v1/transfers", """
                {"fromAccountId": "%s", "toAccountId": "%s", "amountMinor": %s,
                 "currency": "%s", "reference": "Rent"}""".formatted(from, to, amountMinor, currency));
    }

    private long balance(String account) {
        Number balance = read(get("/api/v1/accounts/" + account), "$.balanceMinor");
        return balance.longValue();
    }

    private MvcTestResult get(String path) {
        return mvc.get().uri(path).header("Authorization", ADA).exchange();
    }

    private MvcTestResult post(String user, String path, String body) {
        return mvc.post().uri(path).header("Authorization", user)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private static <T> T read(MvcTestResult result, String path) {
        return JsonPath.read(new String(result.getResponse().getContentAsByteArray()), path);
    }

    private static void assertProblem(MvcTestResult result, int status, String type) {
        assertThat(result).hasStatus(status).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.type").isEqualTo("/problems/" + type);
    }
}
