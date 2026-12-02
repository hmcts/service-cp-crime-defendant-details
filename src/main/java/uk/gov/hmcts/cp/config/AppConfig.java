package uk.gov.hmcts.cp.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;

@Configuration
public class AppConfig {

    @Value("${spring.application.name:service-cp-crime-defendant-details}")
    private String applicationName;

    // A plain JDK factory keeps redirects unfollowed; the builder's default factory would follow them.
    @Bean
    public RestClient restClient(final RestClient.Builder restClientBuilder,
                                 final OutboundTracingInterceptor outboundTracingInterceptor) {
        return restClientBuilder
                .requestFactory(new JdkClientHttpRequestFactory())
                .requestInterceptor(outboundTracingInterceptor)
                .build();
    }

    @Bean
    public HttpClient httpClient() {
        return HttpClient.newHttpClient();
    }
}
