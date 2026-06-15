package com.example.switchgate.controller;

import com.example.switchgate.service.Resilience4jMetricsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * REST controller for exposing Resilience4j metrics and health status.
 * Useful for health checks, debugging, and external monitoring systems.
 */
@RestController
@RequestMapping("/api/v1/resilience")
@RequiredArgsConstructor
@Slf4j
public class ResilienceController {

    private final Resilience4jMetricsService metricsService;

    /**
     * Get overall resilience status - useful for health checks.
     */
    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> getStatus() {
        Map<String, Object> status = new HashMap<>();

        boolean hasOpenCircuits = metricsService.hasOpenCircuitBreakers();
        List<String> openCircuits = metricsService.getOpenCircuitBreakers();

        status.put("healthy", !hasOpenCircuits);
        status.put("openCircuitBreakers", openCircuits);
        status.put("openCircuitBreakerCount", openCircuits.size());

        if (hasOpenCircuits) {
            status.put("status", "DEGRADED");
            status.put("message", "Some services are experiencing issues. Check open circuit breakers.");
        } else {
            status.put("status", "HEALTHY");
            status.put("message", "All resilience mechanisms operating normally.");
        }

        return ResponseEntity.ok(status);
    }

    /**
     * Get detailed circuit breaker status.
     */
    @GetMapping("/circuit-breakers")
    public ResponseEntity<Map<String, Map<String, Object>>> getCircuitBreakers() {
        Map<String, Map<String, Object>> circuitBreakers = metricsService.getCircuitBreakerStatus();
        return ResponseEntity.ok(circuitBreakers);
    }

    /**
     * Get retry configuration status.
     */
    @GetMapping("/retries")
    public ResponseEntity<Map<String, Map<String, Object>>> getRetries() {
        Map<String, Map<String, Object>> retries = metricsService.getRetryStatus();
        return ResponseEntity.ok(retries);
    }

    /**
     * Get complete resilience overview.
     */
    @GetMapping("/overview")
    public ResponseEntity<Map<String, Object>> getOverview() {
        Map<String, Object> overview = new HashMap<>();

        overview.put("circuitBreakers", metricsService.getCircuitBreakerStatus());
        overview.put("retries", metricsService.getRetryStatus());

        boolean hasOpenCircuits = metricsService.hasOpenCircuitBreakers();
        List<String> openCircuits = metricsService.getOpenCircuitBreakers();

        overview.put("healthy", !hasOpenCircuits);
        overview.put("openCircuitBreakers", openCircuits);

        return ResponseEntity.ok(overview);
    }
}
