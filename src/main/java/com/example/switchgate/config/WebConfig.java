package com.example.switchgate.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Configuration
@Slf4j
public class WebConfig {

    @Bean
    public RestClient restClient() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) Duration.ofSeconds(2).toMillis());
        factory.setReadTimeout((int) Duration.ofSeconds(5).toMillis());

        return RestClient.builder()
                .requestFactory(factory)
                .requestInterceptor(outboundLoggingInterceptor())
                .build();
    }

    private ClientHttpRequestInterceptor outboundLoggingInterceptor() {
        return (HttpRequest request, byte[] body, ClientHttpRequestExecution execution) -> {
            long start = System.nanoTime();

            log.info("OUT --> {} {}", request.getMethod(), request.getURI());

            if (log.isTraceEnabled() && body.length > 0) {
                log.trace("OUT --> body={}", new String(body, StandardCharsets.UTF_8));
            }

            ClientHttpResponse response;
            try {
                response = execution.execute(request, body);
            } catch (Exception e) {
                long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
                log.error("OUT <-- {} {} ({}ms) - {}", request.getMethod(), request.getURI(), elapsed, e.getMessage());
                throw e;
            }

            long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            log.info("OUT <-- {} {} {} ({}ms)", request.getMethod(), request.getURI(),
                    response.getStatusCode(), elapsed);

            return response;
        };
    }
}
