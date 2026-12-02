package uk.gov.hmcts.cp.integration;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import lombok.SneakyThrows;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import uk.gov.hmcts.cp.clients.CaseUrnMapperClient;
import uk.gov.hmcts.cp.clients.ProgressionClient;
import uk.gov.hmcts.cp.filters.http.UUIDService;

import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static java.net.HttpURLConnection.HTTP_OK;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.cp.filters.http.TracingFilter.CORRELATION_ID_KEY;

class TracingIntegrationTest extends IntegrationTestBase {

    private static final int BACKEND_PORT = 8081;
    private static final String CASE_URN = "20GD1234567";
    private static final String CASE_ID = "6c7fd04c-0dae-4c96-aaff-bc60f4e0d431";
    private static final String INBOUND_CORRELATION_ID = "caller-correlation-id-0001";
    private static final String GENERATED_CORRELATION_ID = "99999999-8888-7777-6666-555555555555";

    @MockitoBean
    private UUIDService uuidService;

    private final ListAppender<ILoggingEvent> clientLogs = new MdcCapturingListAppender();
    private final Logger mapperClientLogger = (Logger) LoggerFactory.getLogger(CaseUrnMapperClient.class);
    private final Logger progressionClientLogger = (Logger) LoggerFactory.getLogger(ProgressionClient.class);

    private WireMockServer backend;

    @BeforeEach
    void beforeEach() {
        backend = new WireMockServer(WireMockConfiguration.options().port(BACKEND_PORT));
        backend.start();
        stubBackends();
        clientLogs.start();
        mapperClientLogger.addAppender(clientLogs);
        progressionClientLogger.addAppender(clientLogs);
    }

    @AfterEach
    void afterEach() {
        mapperClientLogger.detachAppender(clientLogs);
        progressionClientLogger.detachAppender(clientLogs);
        clientLogs.stop();
        backend.stop();
    }

    @Test
    void inbound_correlation_id_should_be_echoed_logged_and_forwarded_to_both_backends() throws Exception {
        final MvcResult result = mockMvc.perform(defendantsRequest().header(CORRELATION_ID_KEY, INBOUND_CORRELATION_ID))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(result.getResponse().getHeader(CORRELATION_ID_KEY)).isEqualTo(INBOUND_CORRELATION_ID);
        assertThat(clientLogs.list).isNotEmpty()
                .allSatisfy(event -> assertThat(event.getMDCPropertyMap())
                        .containsEntry(CORRELATION_ID_KEY, INBOUND_CORRELATION_ID));
        verifyBothBackendsReceived(INBOUND_CORRELATION_ID);
    }

    @Test
    void missing_correlation_id_should_be_generated_echoed_logged_and_forwarded_to_both_backends() throws Exception {
        when(uuidService.randomString()).thenReturn(GENERATED_CORRELATION_ID);

        final MvcResult result = mockMvc.perform(defendantsRequest())
                .andExpect(status().isOk())
                .andReturn();

        assertThat(result.getResponse().getHeader(CORRELATION_ID_KEY)).isEqualTo(GENERATED_CORRELATION_ID);
        assertThat(clientLogs.list).isNotEmpty()
                .allSatisfy(event -> assertThat(event.getMDCPropertyMap())
                        .containsEntry(CORRELATION_ID_KEY, GENERATED_CORRELATION_ID));
        verifyBothBackendsReceived(GENERATED_CORRELATION_ID);
    }

    private MockHttpServletRequestBuilder defendantsRequest() {
        return MockMvcRequestBuilders.get("/defendants/cases/{case_urn}", CASE_URN)
                .accept(MediaType.APPLICATION_JSON);
    }

    private void stubBackends() {
        backend.stubFor(get(urlEqualTo(mapperPath())).willReturn(aResponse()
                .withStatus(HTTP_OK)
                .withHeader("Content-Type", "application/json")
                .withBody(String.format("{\"caseUrn\":\"%s\", \"caseId\":\"%s\"}", CASE_URN, CASE_ID))));
        backend.stubFor(get(urlEqualTo(progressionPath())).willReturn(aResponse()
                .withStatus(HTTP_OK)
                .withHeader("Content-Type", "application/json")
                .withBody(readResourceContents("cp_response.json"))));
    }

    private void verifyBothBackendsReceived(final String correlationId) {
        backend.verify(1, getRequestedFor(urlEqualTo(mapperPath()))
                .withHeader(CORRELATION_ID_KEY, equalTo(correlationId)));
        backend.verify(1, getRequestedFor(urlEqualTo(progressionPath()))
                .withHeader(CORRELATION_ID_KEY, equalTo(correlationId)));
    }

    private String mapperPath() {
        return String.format("%s/%s", appProperties.getCaseMapperPath(), CASE_URN);
    }

    private String progressionPath() {
        return String.format("%s/%s", appProperties.getProgressionPath(), CASE_ID);
    }

    @SneakyThrows
    private String readResourceContents(final String resourceName) {
        final URL resource = getClass().getClassLoader().getResource(resourceName);
        return Files.readString(Path.of(resource.toURI()));
    }

    // A plain ListAppender reads MDC lazily, after the filter has already removed it.
    private static final class MdcCapturingListAppender extends ListAppender<ILoggingEvent> {
        @Override
        protected void append(final ILoggingEvent event) {
            event.prepareForDeferredProcessing();
            super.append(event);
        }
    }
}
