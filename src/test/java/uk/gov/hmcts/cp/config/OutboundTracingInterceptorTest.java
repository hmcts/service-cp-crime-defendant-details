package uk.gov.hmcts.cp.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpResponse;
import uk.gov.hmcts.cp.filters.http.UUIDService;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.cp.filters.http.TracingFilter.CORRELATION_ID_KEY;

@ExtendWith(MockitoExtension.class)
class OutboundTracingInterceptorTest {

    private static final String MDC_CORRELATION_ID = "caller-correlation-id-0001";
    private static final String GENERATED_CORRELATION_ID = "99999999-8888-7777-6666-555555555555";
    private static final byte[] BODY = new byte[0];

    @Mock UUIDService uuidService;
    @InjectMocks OutboundTracingInterceptor interceptor;
    @Mock HttpRequest request;
    @Mock ClientHttpRequestExecution execution;
    @Mock ClientHttpResponse clientHttpResponse;

    private final HttpHeaders headers = new HttpHeaders();

    @BeforeEach
    void setUp() {
        MDC.clear();
        when(request.getHeaders()).thenReturn(headers);
        when(request.getURI()).thenReturn(URI.create("http://backend.test/path"));
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void outbound_request_should_carry_correlation_id_from_mdc() throws Exception {
        MDC.put(CORRELATION_ID_KEY, MDC_CORRELATION_ID);
        when(execution.execute(request, BODY)).thenReturn(clientHttpResponse);

        final ClientHttpResponse response = interceptor.intercept(request, BODY, execution);

        assertThat(response).isSameAs(clientHttpResponse);
        assertThat(headers.get(CORRELATION_ID_KEY)).containsExactly(MDC_CORRELATION_ID);
    }

    @Test
    void outbound_request_without_mdc_should_generate_correlation_id_and_keep_it_in_mdc() throws Exception {
        when(uuidService.randomString()).thenReturn(GENERATED_CORRELATION_ID);
        when(execution.execute(request, BODY)).thenReturn(clientHttpResponse);

        interceptor.intercept(request, BODY, execution);

        assertThat(headers.get(CORRELATION_ID_KEY)).containsExactly(GENERATED_CORRELATION_ID);
        assertThat(MDC.get(CORRELATION_ID_KEY)).isEqualTo(GENERATED_CORRELATION_ID);
    }

    @Test
    void outbound_request_with_blank_mdc_should_generate_correlation_id() throws Exception {
        MDC.put(CORRELATION_ID_KEY, " ");
        when(uuidService.randomString()).thenReturn(GENERATED_CORRELATION_ID);
        when(execution.execute(request, BODY)).thenReturn(clientHttpResponse);

        interceptor.intercept(request, BODY, execution);

        assertThat(headers.get(CORRELATION_ID_KEY)).containsExactly(GENERATED_CORRELATION_ID);
        assertThat(MDC.get(CORRELATION_ID_KEY)).isEqualTo(GENERATED_CORRELATION_ID);
    }

    @Test
    void outbound_request_should_replace_an_existing_correlation_id_header() throws Exception {
        MDC.put(CORRELATION_ID_KEY, MDC_CORRELATION_ID);
        headers.set(CORRELATION_ID_KEY, "stale-value");
        when(execution.execute(request, BODY)).thenReturn(clientHttpResponse);

        interceptor.intercept(request, BODY, execution);

        assertThat(headers.get(CORRELATION_ID_KEY)).containsExactly(MDC_CORRELATION_ID);
    }
}
