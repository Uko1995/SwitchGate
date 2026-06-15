package com.example.switchgate.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LedgerReserveResponse {
    private boolean success;
    private int status;
    private String message;
    private String reason;
    private Data data;
    private String timestamp;

    @lombok.Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Data {
        private String reservationId;
        private String status;
        private String message;
        private String reason;
    }
}
