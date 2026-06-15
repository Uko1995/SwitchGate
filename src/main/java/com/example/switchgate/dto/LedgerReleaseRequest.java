package com.example.switchgate.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class LedgerReleaseRequest {
    private String reservationId;
    private String reason;
}
