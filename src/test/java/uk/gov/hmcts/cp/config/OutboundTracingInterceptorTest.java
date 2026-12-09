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
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.cp.filters.http.CorrelationId.HEADER;

@ExtendWith(MockitoExtension.class)
class OutboundTracingInterceptorTest {

    private static final String MDC_CORRELATION_ID = "abc.123_XYZ-7.abc.123_XYZ-7.abc1";
    private static final String TOO_SHORT_ID = "abc.123_XYZ-7.abc.123_XYZ-7.abc";
    private static final String GENERATED_CORRELATION_ID = "99999999-8888-7777-6666-555555555555";

    @InjectMocks
    private OutboundTracingInterceptor interceptor;
    @Mock
    private HttpRequest request;
    @Mock
    private ClientHttpRequestExecution execution;
    @Mock
    private ClientHttpResponse clientHttpResponse;
    @Mock
    private UUIDService uuidService;

    @BeforeEach
    void setUp() {
        MDC.clear();
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void outbound_request_should_carry_correlation_id_from_mdc() throws Exception {
        MDC.put(HEADER, MDC_CORRELATION_ID);

        assertThat(interceptAndReadHeader()).isEqualTo(MDC_CORRELATION_ID);
    }

    @Test
    void outbound_request_without_mdc_should_carry_a_generated_correlation_id() throws Exception {
        when(uuidService.randomString()).thenReturn(GENERATED_CORRELATION_ID);

        assertThat(interceptAndReadHeader()).isEqualTo(GENERATED_CORRELATION_ID);
    }

    @Test
    void outbound_request_with_an_invalid_mdc_value_should_carry_a_generated_correlation_id() throws Exception {
        MDC.put(HEADER, TOO_SHORT_ID);
        when(uuidService.randomString()).thenReturn(GENERATED_CORRELATION_ID);

        assertThat(interceptAndReadHeader()).isEqualTo(GENERATED_CORRELATION_ID);
    }

    @Test
    void outbound_request_with_blank_mdc_should_carry_a_generated_correlation_id() throws Exception {
        MDC.put(HEADER, " ".repeat(40));
        when(uuidService.randomString()).thenReturn(GENERATED_CORRELATION_ID);

        assertThat(interceptAndReadHeader()).isEqualTo(GENERATED_CORRELATION_ID);
    }

    @Test
    void outbound_request_should_never_carry_a_null_or_blank_correlation_id() throws Exception {
        when(uuidService.randomString()).thenReturn(GENERATED_CORRELATION_ID);

        assertThat(interceptAndReadHeader()).isNotBlank();
    }

    private String interceptAndReadHeader() throws Exception {
        final HttpHeaders headers = new HttpHeaders();
        when(request.getHeaders()).thenReturn(headers);
        lenient().when(request.getURI()).thenReturn(URI.create("https://downstream.example/api"));
        when(execution.execute(request, new byte[0])).thenReturn(clientHttpResponse);

        interceptor.intercept(request, new byte[0], execution);

        return headers.getFirst(HEADER);
    }
}
