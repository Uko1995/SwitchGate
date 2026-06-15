package com.example.switchgate.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class AuditLogDto {
    private String service;
    private String action;
    private String performedBy;
    private Boolean success;
    private LocalDateTime timestamp;
    private String transactionId;
    private String reservationId;
    private String merchantId;
}
