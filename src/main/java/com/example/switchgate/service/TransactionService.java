package com.example.switchgate.service;

import com.example.switchgate.client.LedgerClient;
import com.example.switchgate.client.SettlementClient;
import com.example.switchgate.dto.*;
import com.example.switchgate.entity.Transaction;
import com.example.switchgate.entity.TransactionStatus;
import com.example.switchgate.exception.BusinessException;
import com.example.switchgate.repository.TransactionRepository;
import com.example.switchgate.producer.RabbitMQProducer;
import com.example.switchgate.util.CardEncryptionUtil;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;

@Service
@Slf4j
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final LedgerClient ledgerClient;
    private final SettlementClient settlementClient;
    private final CardEncryptionUtil cardEncryptionUtil;
    private final RabbitMQProducer rabbitMQProducer;
    private final LedgerFailureReasonMapper failureReasonMapper;
    private final TransactionTemplate txTemplate;

    @Value("${card.limit.min-amount}")
    private BigDecimal minAmount;

    @Value("${card.limit.max-amount}")
    private BigDecimal maxAmount;

    public TransactionService(TransactionRepository transactionRepository,
                              LedgerClient ledgerClient,
                              SettlementClient settlementClient,
                              CardEncryptionUtil cardEncryptionUtil,
                              RabbitMQProducer rabbitMQProducer,
                              LedgerFailureReasonMapper failureReasonMapper,
                              PlatformTransactionManager transactionManager) {
        this.transactionRepository = transactionRepository;
        this.ledgerClient = ledgerClient;
        this.settlementClient = settlementClient;
        this.cardEncryptionUtil = cardEncryptionUtil;
        this.rabbitMQProducer = rabbitMQProducer;
        this.failureReasonMapper = failureReasonMapper;
        this.txTemplate = new TransactionTemplate(transactionManager);
    }

    public AuthorizeResponse authorize(AuthorizeRequest request, String idempotencyKey) {
        validateCardLimits(request);

        String encryptedCard = encryptCard(request.getCardNumber());
        String maskedPan = CardEncryptionUtil.maskPan(request.getCardNumber());
        String lastFour = CardEncryptionUtil.getLastFourDigits(request.getCardNumber());

        Transaction tx = persistPending(request, idempotencyKey, encryptedCard, maskedPan, lastFour);
        sendAuditLog("PAYMENT_INITIATED", true, tx);

        LedgerReserveResponse reserveResponse;
        try {
            // Use CompletableFuture with timeout for async operation
            CompletableFuture<LedgerReserveResponse> future = ledgerClient.reserve(LedgerReserveRequest.builder()
                    .transactionId(tx.getId().toString())
                    .merchantId(request.getMerchantId())
                    .amount(request.getAmount())
                    .currency(request.getCurrency())
                    .build());

            // Wait for completion with timeout (Resilience4j TimeLimiter handles the actual timeout)
            reserveResponse = future.get(10, TimeUnit.SECONDS);
        } catch (CompletionException e) {
            // Unwrap completion exception
            Throwable cause = e.getCause();
            handleReserveException(tx, cause != null ? cause : e);
            throw new BusinessException("Fund reservation failed", "RESERVE_FAILED", 502, e);
        } catch (RestClientResponseException e) {
            handleReserveException(tx, e);
            if (e.getStatusCode().equals(HttpStatusCode.valueOf(404))) {
                throw new BusinessException("Merchant not found", "MERCHANT_NOT_FOUND", 404, e);
            }
            throw new BusinessException("Fund reservation failed", "RESERVE_FAILED", 502, e);
        } catch (Exception e) {
            handleReserveException(tx, e);
            throw new BusinessException("Fund reservation failed", "RESERVE_FAILED", 502, e);
        }

        if (reserveResponse == null || !reserveResponse.isSuccess()
                || reserveResponse.getData() == null || !"RESERVED".equals(reserveResponse.getData().getStatus())) {

            // Extract detailed failure reason from response
            String technicalReason = extractFailureReason(reserveResponse);
            String userMessage = failureReasonMapper.toUserMessage(technicalReason);
            LedgerFailureReasonMapper.FailureCategory category = failureReasonMapper.categorize(technicalReason);
            int httpStatus = failureReasonMapper.getRecommendedHttpStatus(technicalReason);

            // Log detailed failure information
            log.warn("Reservation failed for transaction {}. Reason: {} (Category: {})",
                    tx.getId(), technicalReason, category);

            // Store both technical reason and user message in database
            updateFailedWithReason(tx, userMessage, technicalReason, category.name());
            sendAuditLog("RESERVATION_REJECTED", false, tx);

            // Return user-friendly error with technical details for debugging
            throw new BusinessException(userMessage, "RESERVE_REJECTED_" + technicalReason, httpStatus);
        }

        log.info("Reservation successful for transaction {}: reservationId={}",
                tx.getId(), reservationId(reserveResponse));

        String reservationId = reservationId(reserveResponse);
        updateAuthorized(tx, reservationId);
        sendAuditLog("FUNDS_RESERVED", true, tx);

        SettleResponse settleResponse;
        try {
            // Use CompletableFuture with timeout for async operation
            CompletableFuture<SettleResponse> future = settlementClient.settle(SettleRequest.builder()
                    .transactionId(tx.getId().toString())
                    .reservationId(reservationId)
                    .amount(request.getAmount())
                    .currency(request.getCurrency())
                    .merchantId(request.getMerchantId())
                    .build());

            // Wait for completion with timeout
            settleResponse = future.get(15, TimeUnit.SECONDS);
        } catch (CompletionException e) {
            // Unwrap completion exception
            Throwable cause = e.getCause();
            handleSettleException(tx, reservationId, cause != null ? cause : e);
            throw new BusinessException("Settlement failed, funds reversed", "SETTLEMENT_FAILED", 502, e);
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().equals(HttpStatusCode.valueOf(409))) {
                log.warn("Duplicate settlement for transaction {}, treating as settled", tx.getId());
                updateSettled(tx);
                sendAuditLog("PAYMENT_SETTLED", true, tx);
                return buildResponse(tx, TransactionStatus.SETTLED);
            }
            handleSettleException(tx, reservationId, e);
            throw new BusinessException("Settlement failed, funds reversed", "SETTLEMENT_FAILED", 502, e);
        } catch (Exception e) {
            handleSettleException(tx, reservationId, e);
            throw new BusinessException("Settlement failed, funds reversed", "SETTLEMENT_FAILED", 502, e);
        }

        if (settleResponse == null || !settleResponse.isSuccess()
                || settleResponse.getData() == null || !"COMPLETED".equals(settleResponse.getData().getStatus())) {
            String detail = settleResponse != null && settleResponse.getData() != null
                    ? settleResponse.getData().getErrorCode() + ": " + settleResponse.getData().getErrorMessage()
                    : "Settlement rejected";
            log.error("Settlement rejected for transaction {}: {}", tx.getId(), detail);
            sendAuditLog("SETTLEMENT_REJECTED", false, tx);
            compensateReverse(tx);
            throw new BusinessException("Settlement rejected: " + detail, "SETTLEMENT_REJECTED", 402);
        }

        updateSettled(tx);
        sendAuditLog("PAYMENT_SETTLED", true, tx);
        log.info("Settlement successful for transaction {}", tx.getId());

        return buildResponse(tx, TransactionStatus.SETTLED);
    }

    private void handleReserveException(Transaction tx, Throwable e) {
        String reason = "Reservation failed: " + e.getMessage();
        updateFailed(tx, reason);
        sendAuditLog("RESERVATION_FAILED", false, tx);
    }

    /**
     * Extracts failure reason from LedgerReserveResponse with priority:
     * 1. Top-level reason field
     * 2. Nested data.reason field
     * 3. Top-level message field
     * 4. Nested data.message field
     * 5. Status code
     */
    private String extractFailureReason(LedgerReserveResponse response) {
        if (response == null) {
            return "NO_RESPONSE";
        }

        // Priority 1: Top-level reason field (most specific)
        if (hasValue(response.getReason())) {
            return response.getReason().toUpperCase().trim();
        }

        // Priority 2: Nested data.reason field
        if (response.getData() != null && hasValue(response.getData().getReason())) {
            return response.getData().getReason().toUpperCase().trim();
        }

        // Priority 3: Top-level message
        if (hasValue(response.getMessage())) {
            return response.getMessage().toUpperCase().trim();
        }

        // Priority 4: Nested data.message
        if (response.getData() != null && hasValue(response.getData().getMessage())) {
            return response.getData().getMessage().toUpperCase().trim();
        }

        // Fallback: Status code
        String status = response.getData() != null ? response.getData().getStatus() : "UNKNOWN";
        return "RESERVATION_FAILED_" + status;
    }

    private boolean hasValue(String str) {
        return str != null && !str.trim().isEmpty();
    }

    private void handleSettleException(Transaction tx, String reservationId, Throwable e) {
        log.error("Settlement failed for transaction {}, triggering reverse", tx.getId(), e);
        sendAuditLog("SETTLEMENT_FAILED", false, tx);
        compensateReverse(tx);
    }

    private void validateCardLimits(AuthorizeRequest request) {
        if (request.getAmount().compareTo(minAmount) < 0) {
            throw new BusinessException("Amount below minimum", "AMOUNT_BELOW_MIN", 400,
                    "Minimum amount is " + minAmount);
        }
        if (request.getAmount().compareTo(maxAmount) > 0) {
            throw new BusinessException("Amount exceeds maximum", "AMOUNT_EXCEEDS_MAX", 400,
                    "Maximum amount is " + maxAmount);
        }
    }

    private String encryptCard(String cardNumber) {
        try {
            return cardEncryptionUtil.encryptCardNumber(cardNumber);
        } catch (Exception e) {
            throw new BusinessException("Card encryption failed", "ENCRYPTION_ERROR", 500, e);
        }
    }

    private Transaction persistPending(AuthorizeRequest request, String idempotencyKey,
                                       String encryptedCard, String maskedPan, String lastFour) {
        return txTemplate.execute(status -> {
            Transaction tx = buildTransaction(request, idempotencyKey, encryptedCard, maskedPan, lastFour);
            tx.setStatus(TransactionStatus.PENDING);
            return transactionRepository.save(tx);
        });
    }

    private void updateAuthorized(Transaction tx, String reservationId) {
        txTemplate.executeWithoutResult(status -> {
            tx.setLedgerReservationId(reservationId);
            tx.setStatus(TransactionStatus.AUTHORIZED);
            transactionRepository.save(tx);
        });
    }

    private void updateFailed(Transaction tx, String reason) {
        txTemplate.executeWithoutResult(status -> {
            tx.setStatus(TransactionStatus.FAILED);
            tx.setFailureReason(reason);
            transactionRepository.save(tx);
        });
    }

    /**
     * Updates transaction with detailed failure information including reason code and category.
     */
    private void updateFailedWithReason(Transaction tx, String userMessage, String technicalReason, String category) {
        txTemplate.executeWithoutResult(status -> {
            tx.setStatus(TransactionStatus.FAILED);
            tx.setFailureReason(userMessage);
            tx.setFailureReasonCode(technicalReason);
            tx.setFailureCategory(category);
            transactionRepository.save(tx);
        });
    }

    private void updateSettled(Transaction tx) {
        txTemplate.executeWithoutResult(status -> {
            tx.setStatus(TransactionStatus.SETTLED);
            transactionRepository.save(tx);
        });
    }

    private void compensateReverse(Transaction tx) {
        try {
            CompletableFuture<Void> future = ledgerClient.release(LedgerReleaseRequest.builder()
                    .reservationId(tx.getLedgerReservationId())
                    .reason("SETTLEMENT_FAILED")
                    .build());

            // Wait for release with timeout
            future.get(5, TimeUnit.SECONDS);

            updateReversed(tx);
            sendAuditLog("FUNDS_REVERSED", true, tx);
        } catch (CompletionException e) {
            Throwable cause = e.getCause();
            log.error("Reverse call also failed for transaction {}, caused by: {}, will need manual reconciliation",
                    tx.getId(), cause != null ? cause : e);
            updateFailedState(tx, "Settlement failed and reverse also failed: " + (cause != null ? cause.getMessage() : e.getMessage()));
            sendAuditLog("REVERSE_FAILED", false, tx);
        } catch (Exception e) {
            log.error("Reverse call also failed for transaction {}, will need manual reconciliation",
                    tx.getId(), e);
            updateFailedState(tx, "Settlement failed and reverse also failed: " + e.getMessage());
            sendAuditLog("REVERSE_FAILED", false, tx);
        }
    }

    private void updateReversed(Transaction tx) {
        txTemplate.executeWithoutResult(status -> {
            tx.setStatus(TransactionStatus.REVERSED);
            tx.setFailureReason("Settlement failed, funds reversed");
            transactionRepository.save(tx);
        });
    }

    private void updateFailedState(Transaction tx, String reason) {
        txTemplate.executeWithoutResult(status -> {
            tx.setStatus(TransactionStatus.FAILED);
            tx.setFailureReason(reason);
            transactionRepository.save(tx);
        });
    }

    private Transaction buildTransaction(AuthorizeRequest request, String idempotencyKey,
                                         String encryptedCard, String maskedPan, String lastFour) {
        return Transaction.builder()
                .idempotencyKey(idempotencyKey)
                .cardNumber(encryptedCard)
                .maskedPan(maskedPan)
                .lastFourCardDigits(lastFour)
                .amount(request.getAmount())
                .currency(request.getCurrency())
                .merchantId(request.getMerchantId())
                .merchantName(request.getMerchantName())
                .status(TransactionStatus.PENDING)
                .build();
    }

    private static String reservationId(LedgerReserveResponse response) {
        return response.getData() != null ? response.getData().getReservationId() : null;
    }

    private void sendAuditLog(String action, boolean success, Transaction tx) {
        AuditLogDto event = new AuditLogDto();
        event.setService("payment-gateway");
        event.setAction(action);
        event.setPerformedBy("system");
        event.setSuccess(success);
        event.setTimestamp(LocalDateTime.now());
        event.setTransactionId(tx.getId() != null ? tx.getId().toString() : null);
        event.setReservationId(tx.getLedgerReservationId());
        event.setMerchantId(tx.getMerchantId());
        rabbitMQProducer.log(event);
    }

    private AuthorizeResponse buildResponse(Transaction tx, TransactionStatus status) {
        return AuthorizeResponse.builder()
                .transactionId(tx.getId().toString())
                .status(status)
                .reservationId(tx.getLedgerReservationId())
                .maskedPan(tx.getMaskedPan())
                .amount(tx.getAmount())
                .currency(tx.getCurrency())
                .build();
    }
}
