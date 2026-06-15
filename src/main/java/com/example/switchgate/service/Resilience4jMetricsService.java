package com.example.switchgate.service;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryRegistry;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

/**
 * Service to expose Resilience4j metrics for Grafana monitoring.
 * Provides custom metrics beyond the standard Resilience4j Micrometer integration.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class Resilience4jMetricsService {

    private final CircuitBreakerRegistry circuitBreakerRegistry;
    private final RetryRegistry retryRegistry;
    // timeLimiterRegistry removed because current Resilience4j version in this project
    // does not expose the expected metrics API; keep time limiter instrumentation out
    // until the library or project's requirements are updated.
    private final MeterRegistry meterRegistry;

    // removed unused metric counters - Micrometer gauges are registered directly from registries

    @PostConstruct
    public void initialize() {
        log.info("Initializing Resilience4jMetricsService");

        // Register custom metrics for circuit breakers
        registerCircuitBreakerMetrics();

        // Register custom metrics for retries
        registerRetryMetrics();

        log.info("Resilience4jMetricsService initialized successfully");
    }

    private void registerCircuitBreakerMetrics() {
        for (CircuitBreaker cb : circuitBreakerRegistry.getAllCircuitBreakers()) {
            String name = cb.getName();

            // Gauge for failure rate
            Gauge.builder("resilience4j.circuitbreaker.failure.rate", cb,
                    c -> c.getMetrics().getFailureRate())
                    .tag("name", name)
                    .description("Circuit breaker failure rate percentage")
                    .register(meterRegistry);

            // Gauge for state (0=CLOSED, 1=OPEN, 2=HALF_OPEN, -1=DISABLED, -2=METRICS_ONLY)
            Gauge.builder("resilience4j.circuitbreaker.state", cb,
                    c -> getStateValue(c.getState()))
                    .tag("name", name)
                    .description("Circuit breaker state (0=CLOSED, 1=OPEN, 2=HALF_OPEN)")
                    .register(meterRegistry);

            // Gauge for number of failed calls
            Gauge.builder("resilience4j.circuitbreaker.calls.failed", cb,
                    c -> c.getMetrics().getNumberOfFailedCalls())
                    .tag("name", name)
                    .description("Number of failed calls")
                    .register(meterRegistry);

            // Gauge for number of successful calls
            Gauge.builder("resilience4j.circuitbreaker.calls.successful", cb,
                    c -> c.getMetrics().getNumberOfSuccessfulCalls())
                    .tag("name", name)
                    .description("Number of successful calls")
                    .register(meterRegistry);

            // Gauge for number of not permitted calls (circuit open)
            Gauge.builder("resilience4j.circuitbreaker.calls.not.permitted", cb,
                    c -> c.getMetrics().getNumberOfNotPermittedCalls())
                    .tag("name", name)
                    .description("Number of calls rejected due to circuit being OPEN")
                    .register(meterRegistry);

            // Gauge for slow call rate
            Gauge.builder("resilience4j.circuitbreaker.slow.call.rate", cb,
                    c -> c.getMetrics().getSlowCallRate())
                    .tag("name", name)
                    .description("Slow call rate percentage")
                    .register(meterRegistry);

            log.debug("Registered circuit breaker metrics for: {}", name);
        }
    }

    private void registerRetryMetrics() {
        for (Retry retry : retryRegistry.getAllRetries()) {
            String name = retry.getName();

            // Gauge for number of successful calls without retry
            Gauge.builder("resilience4j.retry.calls.successful.without.retry", retry,
                    r -> r.getMetrics().getNumberOfSuccessfulCallsWithoutRetryAttempt())
                    .tag("name", name)
                    .description("Number of successful calls without retry")
                    .register(meterRegistry);

            // Gauge for number of successful calls with retry
            Gauge.builder("resilience4j.retry.calls.successful.with.retry", retry,
                    r -> r.getMetrics().getNumberOfSuccessfulCallsWithRetryAttempt())
                    .tag("name", name)
                    .description("Number of successful calls with retry")
                    .register(meterRegistry);

            // Gauge for number of failed calls without retry
            Gauge.builder("resilience4j.retry.calls.failed.without.retry", retry,
                    r -> r.getMetrics().getNumberOfFailedCallsWithoutRetryAttempt())
                    .tag("name", name)
                    .description("Number of failed calls without retry")
                    .register(meterRegistry);

            // Gauge for number of failed calls with retry
            Gauge.builder("resilience4j.retry.calls.failed.with.retry", retry,
                    r -> r.getMetrics().getNumberOfFailedCallsWithRetryAttempt())
                    .tag("name", name)
                    .description("Number of failed calls with retry")
                    .register(meterRegistry);

            log.debug("Registered retry metrics for: {}", name);
        }
    }

    // time limiter metrics registration removed (see note above)

    private double getStateValue(CircuitBreaker.State state) {
        // Map known circuit breaker states to numeric values for gauges.
        // Include a default to ensure the switch is exhaustive for compilation.
        return switch (state) {
            case CLOSED -> 0;
            case OPEN -> 1;
            case HALF_OPEN -> 2;
            case DISABLED -> -1;
            case METRICS_ONLY -> -2;
            default -> -3;
        };
    }

    /**
     * Get current status summary of all circuit breakers.
     * Useful for health checks and dashboards.
     */
    public Map<String, Map<String, Object>> getCircuitBreakerStatus() {
        Map<String, Map<String, Object>> status = new HashMap<>();

        for (CircuitBreaker cb : circuitBreakerRegistry.getAllCircuitBreakers()) {
            Map<String, Object> cbStatus = new HashMap<>();
            cbStatus.put("state", cb.getState().name());
            cbStatus.put("failureRate", cb.getMetrics().getFailureRate());
            cbStatus.put("slowCallRate", cb.getMetrics().getSlowCallRate());
            cbStatus.put("failedCalls", cb.getMetrics().getNumberOfFailedCalls());
            cbStatus.put("successfulCalls", cb.getMetrics().getNumberOfSuccessfulCalls());
            cbStatus.put("notPermittedCalls", cb.getMetrics().getNumberOfNotPermittedCalls());
            status.put(cb.getName(), cbStatus);
        }

        return status;
    }

    /**
     * Get current status summary of all retry configurations.
     */
    public Map<String, Map<String, Object>> getRetryStatus() {
        Map<String, Map<String, Object>> status = new HashMap<>();

        for (Retry retry : retryRegistry.getAllRetries()) {
            Map<String, Object> retryStatus = new HashMap<>();
            retryStatus.put("successfulWithoutRetry", retry.getMetrics().getNumberOfSuccessfulCallsWithoutRetryAttempt());
            retryStatus.put("successfulWithRetry", retry.getMetrics().getNumberOfSuccessfulCallsWithRetryAttempt());
            retryStatus.put("failedWithoutRetry", retry.getMetrics().getNumberOfFailedCallsWithoutRetryAttempt());
            retryStatus.put("failedWithRetry", retry.getMetrics().getNumberOfFailedCallsWithRetryAttempt());
            status.put(retry.getName(), retryStatus);
        }

        return status;
    }

    /**
     * Check if any circuit breaker is currently OPEN.
     * Useful for health check endpoints.
     */
    public boolean hasOpenCircuitBreakers() {
        return circuitBreakerRegistry.getAllCircuitBreakers().stream()
                .anyMatch(cb -> cb.getState() == CircuitBreaker.State.OPEN);
    }

    /**
     * Get list of all circuit breakers that are currently OPEN.
     */
    public java.util.List<String> getOpenCircuitBreakers() {
        return circuitBreakerRegistry.getAllCircuitBreakers().stream()
                .filter(cb -> cb.getState() == CircuitBreaker.State.OPEN)
                .map(CircuitBreaker::getName)
                .toList();
    }
}
