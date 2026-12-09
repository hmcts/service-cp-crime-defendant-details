package uk.gov.hmcts.cp.config;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.cp.filters.http.CorrelationId;
import uk.gov.hmcts.cp.filters.http.UUIDService;

import java.io.IOException;

/**
 * Propagates the correlation ID from MDC onto every outbound REST call.
 * Register this on every RestClient or RestTemplate bean the service uses.
 */
@Component
@Slf4j
@AllArgsConstructor
public class OutboundTracingInterceptor implements ClientHttpRequestInterceptor {

    private final UUIDService uuidService;

    @Override
    public ClientHttpResponse intercept(final HttpRequest request,
                                        final byte[] body,
                                        final ClientHttpRequestExecution execution) throws IOException {
        final String correlationId = resolveCorrelationId(request);
        request.getHeaders().set(CorrelationId.HEADER, correlationId);
        log.info("Outbound {} correlationId:{}", request.getURI(), correlationId);
        return execution.execute(request, body);
    }

    private String resolveCorrelationId(final HttpRequest request) {
        String correlationId = MDC.get(CorrelationId.HEADER);
        if (!CorrelationId.isValid(correlationId)) {
            correlationId = uuidService.randomString();
            log.info("No usable correlation ID in MDC for outbound {}. Generated correlationId:{}",
                    request.getURI(), correlationId);
        }
        return correlationId;
    }
}
