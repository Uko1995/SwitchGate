package com.example.switchgate.client;

import com.example.switchgate.dto.LedgerReleaseRequest;
import com.example.switchgate.dto.LedgerReserveRequest;
import com.example.switchgate.dto.LedgerReserveResponse;
import com.example.switchgate.exception.BusinessException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.concurrent.CompletableFuture;

@Component
@Slf4j
@RequiredArgsConstructor
public class LedgerClient {

    private final RestClient restClient;

    @Value("${ledger.base-url}")
    private String ledgerBaseUrl;

    @Retry(name = "ledger", fallbackMethod = "reserveFallback")
    @CircuitBreaker(name = "ledger", fallbackMethod = "reserveFallback")
    @TimeLimiter(name = "ledger")
    public CompletableFuture<LedgerReserveResponse> reserve(LedgerReserveRequest request) {
        return CompletableFuture.supplyAsync(() -> {
            log.info("Reserving funds via ledger: {}", request);
            return restClient.post()
                    .uri(ledgerBaseUrl + "/reserve")
                    .body(request)
                    .retrieve()
                    .body(LedgerReserveResponse.class);
        });
    }

    /**
     * Fallback method for reserve operation.
     * Called when Circuit Breaker is OPEN or all retries exhausted.
     * For reserve operations, we cannot proceed without successful reservation,
     * so we throw a BusinessException with appropriate error details.
     */
    public CompletableFuture<LedgerReserveResponse> reserveFallback(LedgerReserveRequest request, Exception ex) {
        log.error("Reserve fallback triggered for transaction {}. Circuit breaker may be OPEN or retries exhausted. Error: {}",
                request.getTransactionId(), ex.getMessage(), ex);

        throw new BusinessException(
                "Ledger service unavailable. Cannot reserve funds. Please try again later.",
                "LEDGER_UNAVAILABLE",
                503,
                ex
        );
    }

    @Retry(name = "ledger-release", fallbackMethod = "releaseFallback")
    @CircuitBreaker(name = "ledger-release", fallbackMethod = "releaseFallback")
    @TimeLimiter(name = "ledger-release")
    public CompletableFuture<Void> release(LedgerReleaseRequest request) {
        return CompletableFuture.runAsync(() -> {
            log.info("Releasing funds via ledger: {}", request);
            restClient.post()
                    .uri(ledgerBaseUrl + "/release/{reservationId}", request.getReservationId())
                    .body(request)
                    .retrieve()
                    .toBodilessEntity();
        });
    }

    /**
     * Fallback method for release operation.
     * Called when Circuit Breaker is OPEN or all retries exhausted.
     * For release operations (compensation), this is critical - we need manual reconciliation.
     */
    public CompletableFuture<Void> releaseFallback(LedgerReleaseRequest request, Exception ex) {
        log.error("Release fallback triggered for reservation {}. Manual reconciliation required! Error: {}",
                request.getReservationId(), ex.getMessage(), ex);

        // For release operations, we cannot throw an exception that would stop the flow
        // Instead, we log a critical error and return normally
        // The caller (TransactionService) should handle this appropriately
        log.error("CRITICAL: Fund release failed for reservation {}. Reason: {}. " +
                "This requires immediate manual reconciliation to prevent fund locking.",
                request.getReservationId(), request.getReason());

        // Return completed future - the caller needs to handle this gracefully
        // and mark the transaction for manual review
        return CompletableFuture.completedFuture(null);
    }
}
