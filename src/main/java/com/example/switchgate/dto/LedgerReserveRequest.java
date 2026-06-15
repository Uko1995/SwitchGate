package com.example.switchgate.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class LedgerReserveRequest {
    private String transactionId;
    private String merchantId;
    private BigDecimal amount;
    private String currency;
}
