package io.github.theluqio.ledger.security;

import static io.github.theluqio.ledger.TestLogin.ADA;
import static io.github.theluqio.ledger.TestLogin.BEN;
import static io.github.theluqio.ledger.TestLogin.RITA;
import static io.github.theluqio.ledger.TestLogin.TOM;
import static io.github.theluqio.ledger.TestLogin.bearer;
import static io.github.theluqio.ledger.TestLogin.claims;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import java.util.stream.Stream;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.context.WebApplicationContext;

import io.github.theluqio.ledger.TestLogin;

/** What the API refuses: 401 without a valid token, 403 for the wrong role, 404 for other people's data. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestLogin.class)
class SecurityApiTests {

    private static final String ID = "00000000-0000-0000-0000-00000000abcd";

    @Autowired
    private WebApplicationContext context;

    private MockMvcTester mvc;

    @BeforeEach
    void setUp() {
        mvc = TestLogin.mvc(context);
    }

    @ParameterizedTest
    @CsvSource({
            "POST, /api/v1/accounts",
            "GET,  /api/v1/accounts/" + ID,
            "GET,  /api/v1/accounts/" + ID + "/entries",
            "POST, /api/v1/accounts/" + ID + "/deposits",
            "POST, /api/v1/transfers",
            "GET,  /api/v1/transfers/" + ID,
            "GET,  /api/v1/reviews",
            "POST, /api/v1/reviews/" + ID + "/approve",
            "POST, /api/v1/reviews/" + ID + "/reject",
            "GET,  /actuator/info"
    })
    void refusesARequestWithoutAToken(String method, String path) {
        MvcTestResult result = call(null, method, path, "{}");

        assertProblem(result, 401, "unauthorized");
        assertThat(result.getResponse().getHeader("WWW-Authenticate")).startsWith("Bearer");
    }

    @ParameterizedTest
    @MethodSource
    void refusesAnInvalidToken(String authorization) {
        assertProblem(call(authorization, "GET", "/api/v1/accounts/" + ID, ""), 401, "unauthorized");
    }

    static Stream<Arguments> refusesAnInvalidToken() {
        return Stream.of(
                argumentSet("not a token", "Bearer nonsense"),
                argumentSet("expired", bearer(claims("ada", "CUSTOMER")
                        .expirationTime(Date.from(Instant.now().minusSeconds(300))).build())),
                argumentSet("another issuer", bearer(claims("ada", "CUSTOMER")
                        .issuer("http://localhost:8180/realms/other").build())),
                argumentSet("meant for another API", bearer(claims("ada", "CUSTOMER").audience("other-api").build())),
                argumentSet("no subject", bearer(claims(null, "CUSTOMER").build())),
                argumentSet("signed with another key", bearer(claims("ada", "CUSTOMER").build(), TestLogin.newKey())));
    }

    @ParameterizedTest
    @MethodSource
    void refusesTheWrongRole(String authorization, String method, String path) {
        assertProblem(call(authorization, method, path, "{}"), 403, "forbidden");
    }

    static Stream<Arguments> refusesTheWrongRole() {
        return Stream.of(
                argumentSet("customer deposits", ADA, "POST", "/api/v1/accounts/" + ID + "/deposits"),
                argumentSet("customer lists reviews", ADA, "GET", "/api/v1/reviews"),
                argumentSet("customer approves", ADA, "POST", "/api/v1/reviews/" + ID + "/approve"),
                argumentSet("customer rejects", ADA, "POST", "/api/v1/reviews/" + ID + "/reject"),
                argumentSet("teller opens an account", TOM, "POST", "/api/v1/accounts"),
                argumentSet("teller reads an account", TOM, "GET", "/api/v1/accounts/" + ID),
                argumentSet("teller sends a transfer", TOM, "POST", "/api/v1/transfers"),
                argumentSet("teller approves", TOM, "POST", "/api/v1/reviews/" + ID + "/approve"),
                argumentSet("reviewer deposits", RITA, "POST", "/api/v1/accounts/" + ID + "/deposits"),
                argumentSet("reviewer reads entries", RITA, "GET", "/api/v1/accounts/" + ID + "/entries"),
                argumentSet("reviewer sends a transfer", RITA, "POST", "/api/v1/transfers"),
                argumentSet("no role", bearer("eve"), "GET", "/api/v1/accounts/" + ID),
                argumentSet("path without a rule", ADA, "GET", "/api/v1/unknown"));
    }

    @Test
    void healthChecksArePublic() {
        assertThat(call(null, "GET", "/actuator/health", "")).hasStatus(200);
        assertThat(call(null, "GET", "/actuator/health/readiness", "")).hasStatus(200);
    }

    @Test
    void customersCannotSeeOrUseAccountsOfOthers() {
        String adas = openAccount(ADA);
        String bens = openAccount(BEN);
        assertThat(deposit(adas)).hasStatus(201);

        assertProblem(call(BEN, "GET", "/api/v1/accounts/" + adas, ""), 404, "account-not-found");
        assertProblem(call(BEN, "GET", "/api/v1/accounts/" + adas + "/entries", ""), 404, "account-not-found");
        assertProblem(transfer(BEN, adas, bens), 404, "account-not-found");

        MvcTestResult account = call(ADA, "GET", "/api/v1/accounts/" + adas, "");
        assertThat(account).bodyJson().extractingPath("$.balanceMinor").isEqualTo(500);
    }

    @Test
    void onlySenderAndRecipientCanSeeATransfer() {
        String adas = openAccount(ADA);
        assertThat(deposit(adas)).hasStatus(201);
        String path = "/api/v1/transfers/" + id(transfer(ADA, adas, openAccount(BEN)));

        assertThat(call(ADA, "GET", path, "")).hasStatus(200);
        assertThat(call(BEN, "GET", path, "")).hasStatus(200);
        assertProblem(call(bearer("eve", "CUSTOMER"), "GET", path, ""), 404, "transfer-not-found");
    }

    private String openAccount(String authorization) {
        return id(call(authorization, "POST", "/api/v1/accounts", """
                {"ownerName": "Name", "currency": "EUR"}"""));
    }

    private MvcTestResult deposit(String account) {
        return call(TOM, "POST", "/api/v1/accounts/" + account + "/deposits", """
                {"amountMinor": 500}""");
    }

    private MvcTestResult transfer(String authorization, String from, String to) {
        return call(authorization, "POST", "/api/v1/transfers", """
                {"fromAccountId": "%s", "toAccountId": "%s", "amountMinor": 100, "currency": "EUR"}"""
                .formatted(from, to));
    }

    private MvcTestResult call(String authorization, String method, String path, String body) {
        var request = mvc.method(HttpMethod.valueOf(method)).uri(path)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content(body);
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        return request.exchange();
    }

    private static String id(MvcTestResult result) {
        assertThat(result).hasStatus(201);
        return JsonPath.read(new String(result.getResponse().getContentAsByteArray()), "$.id");
    }

    private static void assertProblem(MvcTestResult result, int status, String type) {
        assertThat(result).hasStatus(status).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.type").isEqualTo("/problems/" + type);
    }
}
