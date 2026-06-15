package com.example.switchgate.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class SettleRequest {
    private String transactionId;
    private String reservationId;
    private BigDecimal amount;
    private String currency;
    private String merchantId;
}
