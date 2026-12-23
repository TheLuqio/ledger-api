package io.github.theluqio.ledger.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestLoggingFilterTests {

    private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/accounts/1");
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @Test
    void keepsASafeIdFromTheCallerAndClearsItAfterwards() throws Exception {
        request.addHeader(RequestLoggingFilter.HEADER, "client-42");
        AtomicReference<String> idWhileRunning = new AtomicReference<>();

        new RequestLoggingFilter().doFilter(request, response,
                (req, res) -> idWhileRunning.set(MDC.get(RequestLoggingFilter.MDC_KEY)));

        assertThat(idWhileRunning.get()).isEqualTo("client-42");
        assertThat(response.getHeader(RequestLoggingFilter.HEADER)).isEqualTo("client-42");
        assertThat(MDC.get(RequestLoggingFilter.MDC_KEY)).isNull();
    }

    @Test
    void replacesAnUnsafeId() throws Exception {
        request.addHeader(RequestLoggingFilter.HEADER, "x\nfake log line");

        new RequestLoggingFilter().doFilter(request, response, (req, res) -> { });

        assertThat(UUID.fromString(response.getHeader(RequestLoggingFilter.HEADER))).isNotNull();
    }
}
