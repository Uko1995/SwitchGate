package com.example.switchgate.dto;

import com.example.switchgate.entity.TransactionStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class AuthorizeResponse {

    private String transactionId;

    private TransactionStatus status;

    private String reservationId;

    private String maskedPan;

    private BigDecimal amount;

    private String currency;
}
