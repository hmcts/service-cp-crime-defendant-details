package uk.gov.hmcts.cp.filters.http;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.cp.filters.http.CorrelationId.HEADER;

@ExtendWith(MockitoExtension.class)
class TracingFilterTest {

    private static final String VALID_NON_UUID_ID = "abc.123_XYZ-7.abc.123_XYZ-7.abc1";
    private static final String TOO_SHORT_ID = "abc.123_XYZ-7.abc.123_XYZ-7.abc";
    private static final String GENERATED_ID = "283bdad6-6a67-4e74-9f28-e556d7410e59";

    @Mock
    private HttpServletRequest request;
    @Mock
    private HttpServletResponse response;
    @Mock
    private FilterChain filterChain;
    @Mock
    private UUIDService uuidService;

    @InjectMocks
    private TracingFilter tracingFilter;

    @BeforeEach
    void setUp() {
        MDC.clear();
    }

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
    void filter_should_run_on_an_error_dispatch() {
        assertThat(tracingFilter.shouldNotFilterErrorDispatch()).isFalse();
    }

    @Test
    void a_valid_correlation_id_header_should_be_logged_and_echoed() throws Exception {
        when(request.getHeader(HEADER)).thenReturn(VALID_NON_UUID_ID);

        assertThat(correlationIdInMdcDuringChain()).isEqualTo(VALID_NON_UUID_ID);
        verify(response).setHeader(HEADER, VALID_NON_UUID_ID);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void a_missing_correlation_id_header_should_be_replaced_with_a_generated_one() throws Exception {
        when(uuidService.randomString()).thenReturn(GENERATED_ID);

        assertThat(correlationIdInMdcDuringChain()).isEqualTo(GENERATED_ID);
        verify(response).setHeader(HEADER, GENERATED_ID);
    }

    @Test
    void a_blank_correlation_id_header_should_be_replaced_with_a_generated_one() throws Exception {
        when(request.getHeader(HEADER)).thenReturn(" ".repeat(40));
        when(uuidService.randomString()).thenReturn(GENERATED_ID);

        assertThat(correlationIdInMdcDuringChain()).isEqualTo(GENERATED_ID);
        verify(response).setHeader(HEADER, GENERATED_ID);
    }

    @Test
    void a_correlation_id_header_that_breaks_the_rule_should_be_replaced_with_a_generated_one() throws Exception {
        when(request.getHeader(HEADER)).thenReturn(TOO_SHORT_ID);
        when(uuidService.randomString()).thenReturn(GENERATED_ID);

        assertThat(correlationIdInMdcDuringChain()).isEqualTo(GENERATED_ID);
        verify(response).setHeader(HEADER, GENERATED_ID);
    }

    @Test
    void a_generated_correlation_id_should_be_the_same_one_in_mdc_and_on_the_response() throws Exception {
        when(uuidService.randomString()).thenReturn(GENERATED_ID, "a-second-different-value");

        assertThat(correlationIdInMdcDuringChain()).isEqualTo(GENERATED_ID);
        verify(response).setHeader(HEADER, GENERATED_ID);
    }

    @Test
    void an_error_dispatch_should_reuse_the_id_already_resolved_for_the_request() throws Exception {
        when(request.getAttribute(HEADER)).thenReturn(VALID_NON_UUID_ID);

        assertThat(correlationIdInMdcDuringChain()).isEqualTo(VALID_NON_UUID_ID);
        verify(response).setHeader(HEADER, VALID_NON_UUID_ID);
    }

    @Test
    void a_finished_request_should_leave_nothing_in_mdc_for_the_next_one() throws Exception {
        when(request.getHeader(HEADER)).thenReturn(VALID_NON_UUID_ID);

        tracingFilter.doFilterInternal(request, response, filterChain);

        assertThat(MDC.get(HEADER)).isNull();
    }

    @Test
    void a_request_that_fails_should_still_leave_nothing_in_mdc() throws Exception {
        when(request.getHeader(HEADER)).thenReturn(VALID_NON_UUID_ID);
        doAnswer(invocation -> {
            throw new IllegalStateException("downstream blew up");
        }).when(filterChain).doFilter(request, response);

        try {
            tracingFilter.doFilterInternal(request, response, filterChain);
        } catch (IllegalStateException expected) {
            assertThat(expected).hasMessage("downstream blew up");
        }

        assertThat(MDC.get(HEADER)).isNull();
    }

    private String correlationIdInMdcDuringChain() throws Exception {
        final AtomicReference<String> captured = new AtomicReference<>();
        doAnswer(invocation -> {
            captured.set(MDC.get(HEADER));
            return null;
        }).when(filterChain).doFilter(request, response);

        tracingFilter.doFilterInternal(request, response, filterChain);

        return captured.get();
    }
}
