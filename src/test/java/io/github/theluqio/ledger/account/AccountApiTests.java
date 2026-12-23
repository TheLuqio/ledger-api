package io.github.theluqio.ledger.account;

import static io.github.theluqio.ledger.TestLogin.ADA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.context.WebApplicationContext;

import io.github.theluqio.ledger.TestLogin;

/** Exercises the account endpoints against a real PostgreSQL. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestLogin.class)
class AccountApiTests {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbc;

    private MockMvcTester mvc;

    @BeforeEach
    void setUp() {
        mvc = TestLogin.mvc(context);
    }

    @Test
    void opensAnAccountAndReadsItBack() {
        MvcTestResult created = post("""
                {"ownerName": "Ada Lovelace", "currency": "EUR"}""");

        assertThat(created).hasStatus(201);
        String location = created.getResponse().getHeader("Location");
        assertThat(location).startsWith("/api/v1/accounts/");

        MvcTestResult found = mvc.get().uri(location).header("Authorization", ADA).exchange();
        assertThat(found).hasStatus(200);
        assertThat(found).bodyJson().extractingPath("$.ownerName").isEqualTo("Ada Lovelace");
        assertThat(found).bodyJson().extractingPath("$.currency").isEqualTo("EUR");
        assertThat(found).bodyJson().extractingPath("$.status").isEqualTo("ACTIVE");
        assertThat(found).bodyJson().extractingPath("$.balanceMinor").isEqualTo(0);
        assertThat(found).bodyJson().extractingPath("$.createdAt").isNotNull();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "{\"ownerName\": \" \", \"currency\": \"EUR\"}   | $.errors.ownerName",
            "{\"currency\": \"EUR\"}                         | $.errors.ownerName",
            "{\"ownerName\": \"Ada\", \"currency\": \"eur\"} | $.errors.currency",
            "{\"ownerName\": \"Ada\", \"currency\": \"EURO\"}| $.errors.currency",
            "{\"ownerName\": \"Ada\"}                        | $.errors.currency"
    })
    void rejectsInvalidFields(String body, String errorPath) {
        MvcTestResult result = post(body);

        assertProblem(result, 400, "/problems/invalid-request");
        assertThat(result).bodyJson().extractingPath(errorPath).isNotNull();
    }

    @Test
    void rejectsAnOwnerNameThatIsTooLong() {
        MvcTestResult result = post("""
                {"ownerName": "%s", "currency": "EUR"}""".formatted("a".repeat(101)));

        assertProblem(result, 400, "/problems/invalid-request");
    }

    @Test
    void rejectsAnUnsupportedCurrency() {
        MvcTestResult result = post("""
                {"ownerName": "Ada", "currency": "XYZ"}""");

        assertProblem(result, 400, "/problems/unsupported-currency");
    }

    @Test
    void rejectsMalformedJson() {
        assertThat(post("{not json")).hasStatus(400)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void returns404ForAnUnknownAccount() {
        MvcTestResult result = mvc.get().uri("/api/v1/accounts/{id}", UUID.randomUUID())
                .header("Authorization", ADA).exchange();

        assertProblem(result, 404, "/problems/account-not-found");
    }

    @Test
    void returns400WhenTheIdIsNotAUuid() {
        assertThat(mvc.get().uri("/api/v1/accounts/123").header("Authorization", ADA).exchange()).hasStatus(400)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void hidesSystemAccounts() {
        UUID systemId = jdbc.queryForObject(
                "SELECT id FROM accounts WHERE type = 'SYSTEM' AND currency = 'EUR'", UUID.class);

        MvcTestResult result = mvc.get().uri("/api/v1/accounts/{id}", systemId).header("Authorization", ADA).exchange();

        assertProblem(result, 404, "/problems/account-not-found");
    }

    @Test
    void databaseRefusesANegativeCustomerBalance() {
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO accounts (id, owner_id, owner_name, type, currency, status, balance_minor)
                VALUES (?, 'ada', 'Ada', 'CUSTOMER', 'EUR', 'ACTIVE', -1)""", UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("customer_balance_not_negative");
    }

    @Test
    void databaseRefusesACustomerAccountWithoutAnOwner() {
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO accounts (id, owner_name, type, currency, status)
                VALUES (?, 'Ada', 'CUSTOMER', 'EUR', 'ACTIVE')""", UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("customer_account_has_owner");
    }

    private MvcTestResult post(String body) {
        return mvc.post().uri("/api/v1/accounts")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .header("Authorization", ADA)
                .exchange();
    }

    private static void assertProblem(MvcTestResult result, int status, String type) {
        assertThat(result).hasStatus(status)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.type").isEqualTo(type);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(status);
    }
}
