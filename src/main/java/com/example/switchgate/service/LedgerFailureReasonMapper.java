package com.example.switchgate.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Maps technical failure reason codes from Ledger service to user-friendly messages.
 * Also provides categorization for analytics and reporting.
 */
@Component
@Slf4j
public class LedgerFailureReasonMapper {

    /**
     * Maps technical reason codes to user-friendly messages.
     */
    private static final Map<String, String> USER_FRIENDLY_MESSAGES = Map.ofEntries(
            // Account/Balance Issues
            Map.entry("INSUFFICIENT_FUNDS", "Your account has insufficient funds for this transaction"),
            Map.entry("DAILY_LIMIT_EXCEEDED", "This transaction exceeds your daily spending limit"),
            Map.entry("MONTHLY_LIMIT_EXCEEDED", "This transaction exceeds your monthly spending limit"),
            Map.entry("SINGLE_TRANSACTION_LIMIT_EXCEEDED", "This transaction exceeds your per-transaction limit"),
            Map.entry("ACCOUNT_BLOCKED", "Your account is currently blocked"),
            Map.entry("ACCOUNT_FROZEN", "Your account is currently frozen. Please contact support"),
            Map.entry("ACCOUNT_CLOSED", "Your account has been closed"),
            Map.entry("ACCOUNT_NOT_ACTIVE", "Your account is not active. Please complete activation"),

            // Card Issues
            Map.entry("CARD_EXPIRED", "Your card has expired"),
            Map.entry("CARD_BLOCKED", "Your card has been blocked"),
            Map.entry("CARD_NOT_ACTIVE", "Your card is not active"),
            Map.entry("CARD_INVALID", "Invalid card details provided"),
            Map.entry("CVV_INVALID", "Invalid security code (CVV)"),
            Map.entry("PIN_INVALID", "Invalid PIN"),
            Map.entry("CARD_NOT_SUPPORTED", "This card type is not supported"),

            // Merchant/Transaction Issues
            Map.entry("INVALID_MERCHANT", "This merchant is not authorized to process your card"),
            Map.entry("MERCHANT_BLOCKED", "This merchant has been blocked"),
            Map.entry("MERCHANT_LIMIT_EXCEEDED", "Merchant transaction limit exceeded"),
            Map.entry("CURRENCY_NOT_SUPPORTED", "This currency is not supported for your account"),
            Map.entry("INVALID_CURRENCY", "Invalid currency specified"),
            Map.entry("DUPLICATE_TRANSACTION", "Duplicate transaction detected"),
            Map.entry("TRANSACTION_NOT_ALLOWED", "This type of transaction is not allowed"),
            Map.entry("TRANSACTION_AMOUNT_INVALID", "Invalid transaction amount"),
            Map.entry("TRANSACTION_EXPIRED", "Transaction has expired"),

            // Technical/System Issues
            Map.entry("SYSTEM_ERROR", "A system error occurred. Please try again later"),
            Map.entry("TIMEOUT", "The request timed out. Please try again"),
            Map.entry("SERVICE_UNAVAILABLE", "The service is temporarily unavailable"),
            Map.entry("DATABASE_ERROR", "A database error occurred"),
            Map.entry("COMMUNICATION_ERROR", "Communication error with the ledger service"),

            // Validation Issues
            Map.entry("INVALID_REQUEST", "Invalid request parameters"),
            Map.entry("MISSING_FIELD", "Required field is missing"),
            Map.entry("INVALID_FORMAT", "Invalid data format"),
            Map.entry("VALIDATION_FAILED", "Request validation failed"),

            // Fraud/Security
            Map.entry("SUSPECTED_FRAUD", "Transaction flagged as suspicious"),
            Map.entry("VELOCITY_CHECK_FAILED", "Transaction velocity check failed"),
            Map.entry("GEO_RESTRICTION", "Transaction blocked due to geographic restrictions"),
            Map.entry("IP_BLOCKED", "Transaction blocked due to IP restrictions"),

            // Reservation Specific
            Map.entry("RESERVATION_FAILED", "Fund reservation failed"),
            Map.entry("RESERVATION_EXPIRED", "Fund reservation has expired"),
            Map.entry("RESERVATION_NOT_FOUND", "Reservation not found"),
            Map.entry("ALREADY_RESERVED", "Funds already reserved for this transaction"),
            Map.entry("RELEASE_FAILED", "Fund release failed"),
            Map.entry("INSUFFICIENT_RESERVED_FUNDS", "Insufficient reserved funds")
    );

    /**
     * Categorizes failure reasons for analytics.
     */
    public enum FailureCategory {
        ACCOUNT_ISSUE,
        CARD_ISSUE,
        MERCHANT_ISSUE,
        VALIDATION_ERROR,
        TECHNICAL_ERROR,
        FRAUD_SECURITY,
        LIMIT_EXCEEDED,
        UNKNOWN
    }

    /**
     * Maps a technical reason code to a user-friendly message.
     *
     * @param technicalReason the technical reason code from ledger
     * @return user-friendly message, or the original reason if not mapped
     */
    public String toUserMessage(String technicalReason) {
        if (technicalReason == null || technicalReason.trim().isEmpty()) {
            return "Transaction could not be completed";
        }

        String normalizedReason = technicalReason.toUpperCase().trim();
        String message = USER_FRIENDLY_MESSAGES.get(normalizedReason);

        if (message != null) {
            return message;
        }

        // Log unmapped reason for future enhancement
        log.debug("Unmapped ledger failure reason: {}", technicalReason);

        // Return a generic message with the technical reason for debugging
        return "Transaction declined: " + technicalReason;
    }

    /**
     * Gets user-friendly message without exposing technical details.
     *
     * @param technicalReason the technical reason code
     * @return sanitized user-friendly message
     */
    public String toUserMessageSafe(String technicalReason) {
        if (technicalReason == null || technicalReason.trim().isEmpty()) {
            return "Transaction could not be completed";
        }

        String normalizedReason = technicalReason.toUpperCase().trim();
        String message = USER_FRIENDLY_MESSAGES.get(normalizedReason);

        return message != null ? message : "Transaction could not be completed";
    }

    /**
     * Categorizes a failure reason for analytics.
     *
     * @param technicalReason the technical reason code
     * @return the failure category
     */
    public FailureCategory categorize(String technicalReason) {
        if (technicalReason == null || technicalReason.trim().isEmpty()) {
            return FailureCategory.UNKNOWN;
        }

        String normalized = technicalReason.toUpperCase().trim();

        if (normalized.contains("FUND") || normalized.contains("LIMIT") ||
                normalized.contains("BALANCE") || normalized.contains("BLOCKED") ||
                normalized.contains("FROZEN") || normalized.contains("CLOSED")) {
            return FailureCategory.ACCOUNT_ISSUE;
        }

        if (normalized.contains("CARD") || normalized.contains("CVV") || normalized.contains("PIN")) {
            return FailureCategory.CARD_ISSUE;
        }

        if (normalized.contains("MERCHANT") || normalized.contains("CURRENCY")) {
            return FailureCategory.MERCHANT_ISSUE;
        }

        if (normalized.contains("INVALID") || normalized.contains("VALIDATION") ||
                normalized.contains("MISSING") || normalized.contains("FORMAT")) {
            return FailureCategory.VALIDATION_ERROR;
        }

        if (normalized.contains("FRAUD") || normalized.contains("VELOCITY") ||
                normalized.contains("GEO") || normalized.contains("SUSPECTED")) {
            return FailureCategory.FRAUD_SECURITY;
        }

        if (normalized.contains("SYSTEM") || normalized.contains("TIMEOUT") ||
                normalized.contains("UNAVAILABLE") || normalized.contains("DATABASE") ||
                normalized.contains("COMMUNICATION") || normalized.contains("ERROR")) {
            return FailureCategory.TECHNICAL_ERROR;
        }

        return FailureCategory.UNKNOWN;
    }

    /**
     * Checks if a failure is retryable.
     *
     * @param technicalReason the technical reason code
     * @return true if the operation might succeed on retry
     */
    public boolean isRetryable(String technicalReason) {
        if (technicalReason == null) {
            return false;
        }

        String normalized = technicalReason.toUpperCase().trim();

        // Technical errors that might be transient
        return normalized.contains("SYSTEM") ||
                normalized.contains("TIMEOUT") ||
                normalized.contains("UNAVAILABLE") ||
                normalized.contains("COMMUNICATION") ||
                normalized.contains("DATABASE");
    }

    /**
     * Gets HTTP status code recommendation for the failure.
     *
     * @param technicalReason the technical reason code
     * @return recommended HTTP status code
     */
    public int getRecommendedHttpStatus(String technicalReason) {
        if (technicalReason == null) {
            return 400;
        }

        String normalized = technicalReason.toUpperCase().trim();
        FailureCategory category = categorize(normalized);

        return switch (category) {
            case ACCOUNT_ISSUE, CARD_ISSUE -> 402; // Payment Required
            case MERCHANT_ISSUE -> 400; // Bad Request
            case VALIDATION_ERROR -> 400; // Bad Request
            case FRAUD_SECURITY -> 403; // Forbidden
            case TECHNICAL_ERROR -> 502; // Bad Gateway
            case LIMIT_EXCEEDED -> 429; // Too Many Requests
            case UNKNOWN -> 400; // Bad Request
        };
    }
}
