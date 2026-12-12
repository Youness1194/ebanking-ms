package com.ebanking.credit_service.dtos;

import jakarta.validation.constraints.*;

public record DecisionRequest(
        @NotNull Boolean approved,
        @NotBlank @Size(max = 500) String reason) {
}
