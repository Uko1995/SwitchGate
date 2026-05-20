package com.example.switchgate.dto;

import jakarta.validation.constraints.*;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class AuthorizeRequest {
    @NotBlank(message = "Card number is required")
    @Size(max = 19, min = 16, message = "Card number must be between 16 and 19 digits")
    private String cardNumber;

    @NotBlank(message = "CVV is required")
    @Size(min = 3, max = 4, message = "CVV must be between 3 and 4 digits")
    private String cvv;

    @NotBlank(message = "expiry date is required")
    @Pattern(regexp = "^(0[1-9]|1[0-2])/[0-9]{2}$", message = "Expiry date must be in MM/YY format")
    private String expiryDate;

    @NotNull(message = "Amount is required")
    @DecimalMin(value = "100.00", message = "Minimum amount must be 100.00")
    @DecimalMax(value = "10000000.00", message = "Maximum amount must be 10,000,000.00")
    private BigDecimal amount;

    @NotBlank(message = "Currency is required")
    @Size(min = 3, max = 3, message = "Currency must be a 3-letter ISO code")
    private String currency;

    @NotBlank(message = "MerchantId is required")
    private String merchantId;

    @NotBlank(message = "Merchant name is required")
    private String merchantName;
}
