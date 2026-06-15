package com.example.switchgate.config;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.circuitbreaker.event.CircuitBreakerOnStateTransitionEvent;
import io.github.resilience4j.retry.RetryRegistry;
import io.github.resilience4j.retry.event.RetryOnErrorEvent;
import io.github.resilience4j.retry.event.RetryOnRetryEvent;
import io.github.resilience4j.retry.event.RetryOnSuccessEvent;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import io.github.resilience4j.timelimiter.event.TimeLimiterOnTimeoutEvent;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration class for Resilience4j event listeners.
 * Logs important resilience events for debugging and monitoring.
 * These events can also be sent to monitoring systems or alerting tools.
 */
@Configuration
@Slf4j
@RequiredArgsConstructor
public class Resilience4jEventListenerConfig {

    private final CircuitBreakerRegistry circuitBreakerRegistry;
    private final RetryRegistry retryRegistry;
    private final TimeLimiterRegistry timeLimiterRegistry;

    @PostConstruct
    public void registerEventListeners() {
        log.info("Registering Resilience4j event listeners");

        registerCircuitBreakerListeners();
        registerRetryListeners();
        registerTimeLimiterListeners();

        log.info("Resilience4j event listeners registered successfully");
    }

    private void registerCircuitBreakerListeners() {
        circuitBreakerRegistry.getAllCircuitBreakers().forEach(cb -> {
            String name = cb.getName();

            // Listen for state transitions (CLOSED -> OPEN, OPEN -> HALF_OPEN, etc.)
            cb.getEventPublisher()
                    .onStateTransition(event -> handleStateTransition(event, name));

            // Listen for successful calls
            cb.getEventPublisher()
                    .onSuccess(event -> log.debug("Circuit breaker '{}' recorded successful call", name));

            // Listen for error calls
            cb.getEventPublisher()
                    .onError(event -> log.debug("Circuit breaker '{}' recorded error call: {}",
                            name, event.getThrowable().getMessage()));

            // Listen for not permitted calls (when circuit is OPEN)
            cb.getEventPublisher()
                    .onCallNotPermitted(event ->
                            log.warn("Circuit breaker '{}' rejected call - circuit is OPEN", name));

            log.debug("Registered circuit breaker event listeners for: {}", name);
        });
    }

    private void registerRetryListeners() {
        retryRegistry.getAllRetries().forEach(retry -> {
            String name = retry.getName();

            // Listen for retry errors
            retry.getEventPublisher()
                    .onRetry(event -> handleRetryError(event, name));

            // Listen for successful retries
            retry.getEventPublisher()
                    .onSuccess(event -> handleRetrySuccess(event, name));

            // Listen for retry exhaustion
            retry.getEventPublisher()
                    .onError(event -> handleRetryExhausted(event, name));

            // Listen for ignored errors (not retryable)
            retry.getEventPublisher()
                    .onIgnoredError(event -> {
                        String message = event.getLastThrowable() != null
                                ? event.getLastThrowable().getMessage()
                                : "Unknown";
                        log.warn("Retry '{}' ignored error (not retryable): {}", name, message);
                    });

            log.debug("Registered retry event listeners for: {}", name);
        });
    }

    private void registerTimeLimiterListeners() {
        timeLimiterRegistry.getAllTimeLimiters().forEach(tl -> {
            String name = tl.getName();

            // Listen for timeout events
            tl.getEventPublisher()
                    .onTimeout(event -> handleTimeout(event, name));

            // Listen for successful calls
            tl.getEventPublisher()
                    .onSuccess(event ->
                            log.debug("Time limiter '{}' completed successfully", name));

            // Listen for failures
            tl.getEventPublisher()
                    .onError(event ->
                            log.error("Time limiter '{}' failed: {}",
                                    name, event.getThrowable().getMessage(), event.getThrowable()));

            log.debug("Registered time limiter event listeners for: {}", name);
        });
    }

    private void handleStateTransition(CircuitBreakerOnStateTransitionEvent event, String name) {
        String fromState = event.getStateTransition().getFromState().name();
        String toState = event.getStateTransition().getToState().name();

        // Log at different levels based on severity
        if ("CLOSED".equals(fromState) && "OPEN".equals(toState)) {
            // CRITICAL: Circuit opened - service is failing
            log.error("CRITICAL - Circuit Breaker '{}' transitioned: {} -> {}. " +
                            "Service is now rejecting requests. Check downstream service health immediately!",
                    name, fromState, toState);

            // TODO: Send alert to monitoring/alerting system (PagerDuty, Slack, etc.)
            // alertService.sendCircuitBreakerOpenAlert(name);

        } else if ("OPEN".equals(fromState) && "HALF_OPEN".equals(toState)) {
            // Circuit entering half-open state - testing recovery
            log.warn("Circuit Breaker '{}' transitioning: {} -> {}. " +
                            "Attempting to recover - will test with limited traffic.",
                    name, fromState, toState);

        } else if ("HALF_OPEN".equals(fromState) && "CLOSED".equals(toState)) {
            // Circuit recovered
            log.info("SUCCESS - Circuit Breaker '{}' recovered: {} -> {}. " +
                            "Service is healthy again.",
                    name, fromState, toState);

            // TODO: Send recovery notification
            // alertService.sendCircuitBreakerRecoveredAlert(name);

        } else if ("HALF_OPEN".equals(fromState) && "OPEN".equals(toState)) {
            // Circuit failed recovery test
            log.error("Circuit Breaker '{}' failed recovery: {} -> {}. " +
                            "Service still unhealthy. Circuit remains OPEN.",
                    name, fromState, toState);

        } else {
            // Other transitions
            log.info("Circuit Breaker '{}' state transition: {} -> {}",
                    name, fromState, toState);
        }
    }

    private void handleRetryError(RetryOnRetryEvent event, String name) {
        int attempt = event.getNumberOfRetryAttempts();
        int maxAttempts = 3; // Could be fetched from configuration

        if (attempt < maxAttempts) {
            log.warn("Retry '{}' attempt {} failed. Will retry. Error: {}",
                    name, attempt, event.getLastThrowable().getMessage());
        } else {
            log.error("Retry '{}' attempt {} failed. This was the last attempt. Error: {}",
                    name, attempt, event.getLastThrowable().getMessage());
        }
    }

    private void handleRetrySuccess(RetryOnSuccessEvent event, String name) {
        int attempts = event.getNumberOfRetryAttempts();
        if (attempts > 0) {
            log.info("Retry '{}' succeeded after {} attempt(s)", name, attempts + 1);
        }
    }

    private void handleRetryExhausted(RetryOnErrorEvent event, String name) {
        log.error("CRITICAL - Retry '{}' exhausted all attempts ({}). " +
                        "Operation failed permanently. Error: {}",
                name, event.getNumberOfRetryAttempts(),
                event.getLastThrowable().getMessage(),
                event.getLastThrowable());

        // TODO: Send alert for manual investigation
        // alertService.sendRetryExhaustedAlert(name, event.getLastThrowable());
    }

    private void handleTimeout(TimeLimiterOnTimeoutEvent event, String name) {
        log.error("Time Limiter '{}' triggered timeout. Operation exceeded configured time limit.", name);

        // TODO: Send alert if timeouts are frequent
        // alertService.sendTimeoutAlert(name);
    }
}
