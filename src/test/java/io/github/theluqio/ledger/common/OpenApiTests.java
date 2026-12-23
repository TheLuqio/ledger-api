package io.github.theluqio.ledger.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@ActiveProfiles("test")
class OpenApiTests {

    @Autowired
    private WebApplicationContext context;

    @Test
    void documentsRealStatusCodesAndUsableExamples() {
        var docs = MockMvcTester.from(context).get().uri("/v3/api-docs").exchange();

        assertThat(docs).hasStatus(200);
        assertThat(docs).bodyJson().extractingPath("$.paths['/api/v1/accounts'].post.responses")
                .asMap().containsOnlyKeys("201", "400", "401", "403");
        assertThat(docs).bodyJson().extractingPath("$.paths['/api/v1/transfers'].post.responses")
                .asMap().containsOnlyKeys("201", "400", "401", "403", "404", "409", "422");
        assertThat(docs).bodyJson()
                .extractingPath("$.components.schemas.CreateAccountRequest.properties.currency.example")
                .isEqualTo("EUR");
        assertThat(docs).bodyJson()
                .extractingPath("$.components.schemas.CreateTransferRequest.properties.amountMinor.example")
                .isEqualTo(1050);
        assertThat(docs).bodyJson().extractingPath(
                "$.paths['/api/v1/transfers'].post.responses['422'].content['application/problem+json'].schema['$ref']")
                .isEqualTo("#/components/schemas/Problem");
    }
}
