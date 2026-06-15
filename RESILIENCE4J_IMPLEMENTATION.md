# Resilience4j Implementation Guide

This document describes the Resilience4j implementation for the SwitchGate payment gateway, including retry with jitter, circuit breaker patterns, and Grafana monitoring setup.

## Table of Contents

1. [Overview](#overview)
2. [Architecture](#architecture)
3. [Configuration](#configuration)
4. [Implementation Details](#implementation-details)
5. [Monitoring with Grafana](#monitoring-with-grafana)
6. [Alerting](#alerting)
7. [Troubleshooting](#troubleshooting)

---

## Overview

The SwitchGate application uses **Resilience4j** (version 2.2.0) to implement resilient communication patterns with external services:

- **Ledger Service**: Manages fund reservations and releases
- **Settlement Service**: Processes payment settlements

### Implemented Patterns

1. **Retry with Jitter**: Exponential backoff with randomized wait times to prevent thundering herd
2. **Circuit Breaker**: Fast failure when services are unhealthy
3. **Time Limiter**: Timeout protection for long-running operations
4. **Fallback Methods**: Graceful degradation when resilience mechanisms trigger

---

## Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                     SwitchGate Application                   │
│                                                              │
│  ┌─────────────────────────────────────────────────────────┐│
│  │              TransactionService                          ││
│  │  - Orchestrates payment flow                             ││
│  │  - Handles compensation (reverse) on failure             ││
│  └─────────────────────────────────────────────────────────┘│
│                         │                                    │
│           ┌─────────────┼─────────────┐                      │
│           │             │             │                      │
│  ┌────────▼─────┐ ┌─────▼──────┐ ┌───▼────────┐             │
│  │ LedgerClient │ │ LedgerClient│ │Settlement  │             │
│  │   (reserve)  │ │ (release)   │ │  Client    │             │
│  └────────┬─────┘ └─────┬──────┘ └────┬───────┘             │
│           │             │             │                      │
│  ┌────────▼─────────────▼─────────────▼───────┐             │
│  │           Resilience4j Layer                │             │
│  │  ┌──────────────────────────────────────┐  │             │
│  │  │   @Retry with Exponential Backoff    │  │             │
│  │  │   + Randomized Jitter                │  │             │
│  │  └──────────────────────────────────────┘  │             │
│  │  ┌──────────────────────────────────────┐  │             │
│  │  │   @CircuitBreaker                    │  │             │
│  │  │   (CLOSED → OPEN → HALF_OPEN)        │  │             │
│  │  └──────────────────────────────────────┘  │             │
│  │  ┌──────────────────────────────────────┐  │             │
│  │  │   @TimeLimiter                       │  │             │
│  │  │   (Timeout protection)               │  │             │
│  │  └──────────────────────────────────────┘  │             │
│  └────────────────────────────────────────────┘             │
│                         │                                    │
│  ┌──────────────────────▼──────────────────────────────┐    │
│  │            External Services                         │    │
│  │  ┌───────────────┐      ┌──────────────────────┐    │    │
│  │  │ Ledger Service│      │ Settlement Service   │    │    │
│  │  │   (Port 8081) │      │     (Port 8082)      │    │    │
│  │  └───────────────┘      └──────────────────────┘    │    │
│  └──────────────────────────────────────────────────────┘    │
└─────────────────────────────────────────────────────────────┘
```

---

## Configuration

### Instance-Specific Configurations

Each external service operation has tailored resilience settings:

#### 1. Ledger Reserve (`ledger`)
```properties
# Retry: 3 attempts with exponential backoff
resilience4j.retry.configs.ledger.max-attempts=3
resilience4j.retry.configs.ledger.wait-duration=500ms
resilience4j.retry.configs.ledger.exponential-backoff-multiplier=2
resilience4j.retry.configs.ledger.randomized-wait-factor=0.5

# Circuit Breaker: Standard sensitivity
resilience4j.circuitbreaker.configs.ledger.failure-rate-threshold=50
resilience4j.circuitbreaker.configs.ledger.wait-duration-in-open-state=10s

# Time Limiter: 5 seconds
resilience4j.timelimiter.configs.ledger.timeout-duration=5s
```

**Use Case**: Initial fund reservation - standard retry policy

#### 2. Ledger Release (`ledger-release`)
```properties
# Retry: More aggressive (5 attempts, faster)
resilience4j.retry.configs.ledger-release.max-attempts=5
resilience4j.retry.configs.ledger-release.wait-duration=300ms
resilience4j.retry.configs.ledger-release.exponential-backoff-multiplier=1.5
resilience4j.retry.configs.ledger-release.randomized-wait-factor=0.3

# Circuit Breaker: More sensitive
resilience4j.circuitbreaker.configs.ledger-release.failure-rate-threshold=60
resilience4j.circuitbreaker.configs.ledger-release.wait-duration-in-open-state=5s

# Time Limiter: Shorter (3 seconds)
resilience4j.timelimiter.configs.ledger-release.timeout-duration=3s
```

**Use Case**: Compensation/release operations - critical to succeed, faster retries

#### 3. Settlement (`settlement`)
```properties
# Retry: More attempts (4) with longer delays
resilience4j.retry.configs.settlement.max-attempts=4
resilience4j.retry.configs.settlement.wait-duration=800ms
resilience4j.retry.configs.settlement.exponential-backoff-multiplier=2
resilience4j.retry.configs.settlement.randomized-wait-factor=0.5

# Circuit Breaker: Less sensitive (higher threshold)
resilience4j.circuitbreaker.configs.settlement.failure-rate-threshold=70
resilience4j.circuitbreaker.configs.settlement.wait-duration-in-open-state=15s
resilience4j.circuitbreaker.configs.settlement.permitted-number-of-calls-in-half-open-state=5

# Time Limiter: Longer (10 seconds)
resilience4j.timelimiter.configs.settlement.timeout-duration=10s
```

**Use Case**: Settlement processing - more retries since it's critical, higher failure threshold

---

## Implementation Details

### Retry with Jitter

**Without Jitter** (Problem):
```
Time → 0ms    500ms    1000ms    1500ms
       ↑       ↑        ↑         ↑
      Req1    Req2     Req3      Req4  (all retry simultaneously)
```

**With Jitter** (Solution):
```
Time → 0ms    500-750ms   1000-1500ms   2000-3000ms
       ↑       ↑           ↑             ↑
      Req1    Req2        Req3          Req4  (spread out)
```

**Configuration**:
```properties
# 50% jitter means wait time varies by ±50%
# Base: 500ms → Actual: 500ms to 750ms
resilience4j.retry.configs.default.randomized-wait-factor=0.5
```

### Circuit Breaker State Machine

```
┌─────────┐
│  CLOSED │ ← Normal operation
└────┬────┘
     │ Failure rate >= 50%
     │ AND >= 5 calls
     ▼
┌─────────┐
│  OPEN   │ ← Fast failure for 10 seconds
└────┬────┘
     │ After 10s timeout
     ▼
┌───────────┐
│ HALF_OPEN │ ← Test with 3 calls
└─────┬─────┘
      │
      ├─ All succeed ──→ CLOSED
      │
      └─ Any fails ────→ OPEN
```

### Fallback Methods

#### LedgerClient.reserve()
```java
@Retry(name = "ledger", fallbackMethod = "reserveFallback")
@CircuitBreaker(name = "ledger", fallbackMethod = "reserveFallback")
public CompletableFuture<LedgerReserveResponse> reserve(LedgerReserveRequest request)

public CompletableFuture<LedgerReserveResponse> reserveFallback(
    LedgerReserveRequest request, 
    Exception ex
) {
    // Cannot proceed without reservation - throw exception
    throw new BusinessException(
        "Ledger service unavailable. Cannot reserve funds.",
        "LEDGER_UNAVAILABLE",
        503,
        ex
    );
}
```

#### LedgerClient.release()
```java
@Retry(name = "ledger-release", fallbackMethod = "releaseFallback")
@CircuitBreaker(name = "ledger-release", fallbackMethod = "releaseFallback")
public CompletableFuture<Void> release(LedgerReleaseRequest request)

public CompletableFuture<Void> releaseFallback(
    LedgerReleaseRequest request, 
    Exception ex
) {
    // Critical: Log for manual reconciliation
    log.error("CRITICAL: Fund release failed for reservation {}. " +
        "This requires immediate manual reconciliation.",
        request.getReservationId()
    );
    // Return normally - caller handles gracefully
    return CompletableFuture.completedFuture(null);
}
```

#### SettlementClient.settle()
```java
@Retry(name = "settlement", fallbackMethod = "settleFallback")
@CircuitBreaker(name = "settlement", fallbackMethod = "settleFallback")
public CompletableFuture<SettleResponse> settle(SettleRequest request)

public CompletableFuture<SettleResponse> settleFallback(
    SettleRequest request, 
    Exception ex
) {
    // Trigger compensation (reverse) in TransactionService
    throw new BusinessException(
        "Settlement service unavailable. Triggering fund reversal.",
        "SETTLEMENT_UNAVAILABLE",
        503,
        ex
    );
}
```

---

## Monitoring with Grafana

### Available Metrics Endpoints

#### 1. Health Check
```bash
GET /api/v1/resilience/status
```

Response:
```json
{
  "healthy": false,
  "openCircuitBreakers": ["ledger", "settlement"],
  "openCircuitBreakerCount": 2,
  "status": "DEGRADED",
  "message": "Some services are experiencing issues."
}
```

#### 2. Circuit Breaker Metrics
```bash
GET /api/v1/resilience/circuit-breakers
```

Response:
```json
{
  "ledger": {
    "state": "OPEN",
    "failureRate": 60.0,
    "slowCallRate": 0.0,
    "failedCalls": 6,
    "successfulCalls": 4,
    "notPermittedCalls": 12
  }
}
```

#### 3. Retry Metrics
```bash
GET /api/v1/resilience/retries
```

Response:
```json
{
  "ledger": {
    "successfulWithoutRetry": 45,
    "successfulWithRetry": 12,
    "failedWithoutRetry": 3,
    "failedWithRetry": 2
  }
}
```

#### 4. Prometheus Metrics
```bash
GET /actuator/prometheus
```

Key metrics:
```
# Circuit breaker state (0=CLOSED, 1=OPEN, 2=HALF_OPEN)
resilience4j_circuitbreaker_state{name="ledger"} 1

# Failure rate percentage
resilience4j_circuitbreaker_failure_rate{name="ledger"} 60.0

# Number of rejected calls
resilience4j_circuitbreaker_calls_not_permitted{name="ledger"} 12

# Retry metrics
resilience4j_retry_calls_successful_with_retry{name="ledger"} 12
resilience4j_retry_calls_failed_with_retry{name="ledger"} 2
```

### Grafana Dashboard Setup

#### Step 1: Configure Prometheus Data Source
```yaml
# prometheus.yml
scrape_configs:
  - job_name: 'switchgate'
    metrics_path: '/actuator/prometheus'
    static_configs:
      - targets: ['localhost:8080']
    scrape_interval: 5s
```

#### Step 2: Import Dashboard
Create a new dashboard with these panels:

**Panel 1: Circuit Breaker States**
```promql
resilience4j_circuitbreaker_state
```
- Visualization: Stat
- Thresholds: 0 (green), 1 (red), 2 (yellow)

**Panel 2: Failure Rate**
```promql
resilience4j_circuitbreaker_failure_rate
```
- Visualization: Gauge
- Thresholds: 0-50 (green), 50-70 (yellow), 70-100 (red)

**Panel 3: Retry Success Rate**
```promql
(
  resilience4j_retry_calls_successful_without_retry +
  resilience4j_retry_calls_successful_with_retry
) /
(
  resilience4j_retry_calls_successful_without_retry +
  resilience4j_retry_calls_successful_with_retry +
  resilience4j_retry_calls_failed_without_retry +
  resilience4j_retry_calls_failed_with_retry
) * 100
```
- Visualization: Gauge

**Panel 4: Rejected Calls (Circuit Open)**
```promql
rate(resilience4j_circuitbreaker_calls_not_permitted[5m])
```
- Visualization: Graph

---

## Alerting

### Recommended Alerts

#### 1. Circuit Breaker Open
```promql
resilience4j_circuitbreaker_state == 1
```
- Severity: Critical
- Action: Check downstream service health

#### 2. High Failure Rate
```promql
resilience4j_circuitbreaker_failure_rate > 50
```
- Severity: Warning
- Action: Investigate service issues

#### 3. Retry Exhaustion
```promql
rate(resilience4j_retry_calls_failed_with_retry[5m]) > 0
```
- Severity: Warning
- Action: Check for persistent failures

#### 4. Timeout Rate
```promql
rate(resilience4j_timelimiter_calls_failed[5m]) > 0.1
```
- Severity: Warning
- Action: Review timeout configurations

---

## Troubleshooting

### Circuit Breaker Open

**Symptoms**: Fast failures, "LEDGER_UNAVAILABLE" errors

**Diagnosis**:
```bash
curl http://localhost:8080/api/v1/resilience/status
```

**Resolution**:
1. Check downstream service health
2. Review logs for error patterns
3. Wait for automatic recovery (10s) or restart application

### Excessive Retries

**Symptoms**: Slow responses, high latency

**Diagnosis**:
```bash
curl http://localhost:8080/api/v1/resilience/retries
```

**Resolution**:
1. Check network connectivity
2. Review timeout settings
3. Consider reducing max-attempts temporarily

### Manual Reconciliation Needed

**Symptoms**: "CRITICAL: Fund release failed" in logs

**Action**:
1. Check transaction status in database
2. Manually release funds via Ledger Service API
3. Update transaction status to REVERSED

---

## Configuration Tuning Guide

### When to Adjust

| Scenario | Adjustment |
|----------|-----------|
| Service temporarily slow | Increase timeout, add more retries |
| Service completely down | Reduce retries (fail fast) |
| Thundering herd on recovery | Increase jitter factor |
| False positives | Increase failure threshold |
| Critical compensation | More aggressive retry policy |

### Example: Tuning for Slower Network
```properties
# Increase timeouts
resilience4j.timelimiter.configs.ledger.timeout-duration=10s
resilience4j.timelimiter.configs.settlement.timeout-duration=20s

# Increase retry attempts
resilience4j.retry.configs.ledger.max-attempts=5

# Increase wait duration
resilience4j.retry.configs.ledger.wait-duration=1000ms
```

---

## References

- [Resilience4j Documentation](https://resilience4j.readme.io/)
- [Resilience4j Spring Boot](https://resilience4j.readme.io/docs/getting-started-with-spring-boot)
- [Micrometer Prometheus](https://micrometer.io/docs/registry/prometheus)
- [Grafana Documentation](https://grafana.com/docs/)

---

## Support

For questions or issues:
1. Check application logs for Resilience4j events
2. Review metrics at `/api/v1/resilience/overview`
3. Monitor Prometheus metrics at `/actuator/prometheus`
