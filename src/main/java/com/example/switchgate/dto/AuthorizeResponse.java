package com.example.switchgate.dto;

import com.example.switchgate.entity.TransactionStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthorizeResponse {

    private String transactionId;

    private TransactionStatus status;

    private String reservationId;

    private String maskedPan;

    private BigDecimal amount;

    private String currency;
}
