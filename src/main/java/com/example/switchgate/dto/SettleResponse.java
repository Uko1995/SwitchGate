package com.example.switchgate.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class SettleResponse {
    private boolean success;
    private Data data;
    private Error error;
    private String timestamp;

    @lombok.Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Data {
        private String settlementId;
        private String status;
        private String transactionId;
        private String referenceNumber;
        private BigDecimal amount;
        private String currency;
        private String merchantId;
        private String reservationId;
        private String gatewayReference;
        private BigDecimal fee;
        private String settledAt;
        private String errorCode;
        private String errorMessage;
    }

    @lombok.Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Error {
        private String code;
        private String message;
        private boolean retryable;
    }
}
