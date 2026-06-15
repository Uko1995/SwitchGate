package com.example.switchgate.client;

import com.example.switchgate.dto.SettleRequest;
import com.example.switchgate.dto.SettleResponse;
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
public class SettlementClient {

    private final RestClient restClient;

    @Value("${settlement.base-url}")
    private String settlementBaseUrl;

    @Retry(name = "settlement", fallbackMethod = "settleFallback")
    @CircuitBreaker(name = "settlement", fallbackMethod = "settleFallback")
    @TimeLimiter(name = "settlement")
    public CompletableFuture<SettleResponse> settle(SettleRequest request) {
        return CompletableFuture.supplyAsync(() -> {
            log.info("Settling transaction: {}", request);
            return restClient.post()
                    .uri(settlementBaseUrl + "/api/v1/settle")
                    .body(request)
                    .retrieve()
                    .body(SettleResponse.class);
        });
    }

    /**
     * Fallback method for settle operation.
     * Called when Circuit Breaker is OPEN or all retries exhausted.
     * For settlement failures, we must trigger compensation (reverse) to release reserved funds.
     */
    public CompletableFuture<SettleResponse> settleFallback(SettleRequest request, Exception ex) {
        log.error("Settle fallback triggered for transaction {}. Settlement service unavailable. Error: {}",
                request.getTransactionId(), ex.getMessage(), ex);

        // Check if it's a circuit breaker open exception
        boolean isCircuitOpen = ex.getMessage() != null &&
                (ex.getMessage().contains("CircuitBreaker") || ex.getMessage().contains("OPEN"));

        if (isCircuitOpen) {
            log.warn("Settlement circuit breaker is OPEN for transaction {}. " +
                    "Triggering compensation to release reserved funds.", request.getTransactionId());
        } else {
            log.error("Settlement failed after all retries for transaction {}. " +
                    "Triggering compensation to release reserved funds.", request.getTransactionId());
        }

        // Throw exception to trigger compensation in TransactionService
        throw new BusinessException(
                "Settlement service unavailable. Triggering fund reversal. Please check transaction status.",
                "SETTLEMENT_UNAVAILABLE",
                503,
                ex
        );
    }
}
