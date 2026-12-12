package com.ebanking.credit_service.dtos;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record CreateCreditRequest(
        @NotNull @DecimalMin("1.00") @Digits(integer = 12, fraction = 2) BigDecimal amount,
        @Min(1) @Max(360) int durationMonths) {
}
