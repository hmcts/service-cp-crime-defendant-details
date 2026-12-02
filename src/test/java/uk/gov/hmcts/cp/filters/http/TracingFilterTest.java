package uk.gov.hmcts.cp.filters.http;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TracingFilterTest {

    private static final String INBOUND_CORRELATION_ID = "caller-correlation-id-0001";
    private static final String GENERATED_CORRELATION_ID = "283bdad6-6a67-4e74-9f28-e556d7410e59";

    @Mock
    private HttpServletRequest request;
    @Mock
    private HttpServletResponse response;
    @Mock
    private FilterChain filterChain;
    @Mock
    UUIDService uuidService;

    @InjectMocks
    TracingFilter tracingFilter;

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void filter_should_skip_actuators() {
        when(request.getRequestURI()).thenReturn("http://localhost/actuator/info");
        assertThat(tracingFilter.shouldNotFilter(request)).isTrue();

        when(request.getRequestURI()).thenReturn("http://localhost:8080/actuator/info");
        assertThat(tracingFilter.shouldNotFilter(request)).isTrue();

        when(request.getRequestURI()).thenReturn("https://example.com/actuator/info");
        assertThat(tracingFilter.shouldNotFilter(request)).isTrue();
    }

    @Test
    void filter_should_skip_root() {
        when(request.getRequestURI()).thenReturn("http://localhost/");
        assertThat(tracingFilter.shouldNotFilter(request)).isTrue();

        when(request.getRequestURI()).thenReturn("http://localhost:8080/");
        assertThat(tracingFilter.shouldNotFilter(request)).isTrue();

        when(request.getRequestURI()).thenReturn("https://example.com/");
        assertThat(tracingFilter.shouldNotFilter(request)).isTrue();
    }

    @Test
    void filter_should_not_skip_other_url_paths() {
        when(request.getRequestURI()).thenReturn("http://localhost/anything-else");
        assertThat(tracingFilter.shouldNotFilter(request)).isFalse();

        when(request.getRequestURI()).thenReturn("http://localhost:8080/anything-else");
        assertThat(tracingFilter.shouldNotFilter(request)).isFalse();

        when(request.getRequestURI()).thenReturn("https://example.com/a/long/url");
        assertThat(tracingFilter.shouldNotFilter(request)).isFalse();
    }

    @Test
    void doFilterInternal_puts_inbound_correlationId_in_MDC_and_response() throws ServletException, IOException {
        when(request.getHeader(TracingFilter.CORRELATION_ID_KEY)).thenReturn(INBOUND_CORRELATION_ID);
        final AtomicReference<String> mdcDuringChain = captureMdcDuringChain();

        tracingFilter.doFilterInternal(request, response, filterChain);

        verify(response).setHeader(TracingFilter.CORRELATION_ID_KEY, INBOUND_CORRELATION_ID);
        assertThat(mdcDuringChain.get()).isEqualTo(INBOUND_CORRELATION_ID);
        assertThat(MDC.get(TracingFilter.CORRELATION_ID_KEY)).isNull();
    }

    @Test
    void doFilterInternal_generates_one_correlationId_for_MDC_and_response_when_header_absent() throws ServletException, IOException {
        when(uuidService.randomString()).thenReturn(GENERATED_CORRELATION_ID);
        when(request.getHeader(TracingFilter.CORRELATION_ID_KEY)).thenReturn(null);
        final AtomicReference<String> mdcDuringChain = captureMdcDuringChain();

        tracingFilter.doFilterInternal(request, response, filterChain);

        verify(response).setHeader(TracingFilter.CORRELATION_ID_KEY, GENERATED_CORRELATION_ID);
        assertThat(mdcDuringChain.get()).isEqualTo(GENERATED_CORRELATION_ID);
        verify(uuidService, times(1)).randomString();
        assertThat(MDC.get(TracingFilter.CORRELATION_ID_KEY)).isNull();
    }

    @Test
    void doFilterInternal_generates_one_correlationId_for_MDC_and_response_when_header_blank() throws ServletException, IOException {
        when(uuidService.randomString()).thenReturn(GENERATED_CORRELATION_ID);
        when(request.getHeader(TracingFilter.CORRELATION_ID_KEY)).thenReturn("  ");
        final AtomicReference<String> mdcDuringChain = captureMdcDuringChain();

        tracingFilter.doFilterInternal(request, response, filterChain);

        verify(response).setHeader(TracingFilter.CORRELATION_ID_KEY, GENERATED_CORRELATION_ID);
        assertThat(mdcDuringChain.get()).isEqualTo(GENERATED_CORRELATION_ID);
        verify(uuidService, times(1)).randomString();
        assertThat(MDC.get(TracingFilter.CORRELATION_ID_KEY)).isNull();
    }

    @Test
    void doFilterInternal_removes_correlationId_from_MDC_when_chain_throws() throws ServletException, IOException {
        when(request.getHeader(TracingFilter.CORRELATION_ID_KEY)).thenReturn(INBOUND_CORRELATION_ID);
        doThrow(new ServletException("chain failed")).when(filterChain).doFilter(request, response);

        assertThatThrownBy(() -> tracingFilter.doFilterInternal(request, response, filterChain))
                .isInstanceOf(ServletException.class);

        assertThat(MDC.get(TracingFilter.CORRELATION_ID_KEY)).isNull();
    }

    private AtomicReference<String> captureMdcDuringChain() throws ServletException, IOException {
        final AtomicReference<String> mdcDuringChain = new AtomicReference<>();
        doAnswer(invocation -> {
            mdcDuringChain.set(MDC.get(TracingFilter.CORRELATION_ID_KEY));
            return null;
        }).when(filterChain).doFilter(request, response);
        return mdcDuringChain;
    }
}
