package com.ebanking.credit_service.dtos;

import com.ebanking.credit_service.entities.CreditRequest;
import com.ebanking.credit_service.entities.CreditRequest.Channel;
import com.ebanking.credit_service.entities.CreditRequest.Status;

import java.math.BigDecimal;
import java.time.Instant;

public record CreditRequestDTO(
        String reference,
        Long customerId,
        BigDecimal amount,
        int durationMonths,
        Channel channel,
        Status status,
        Instant createdAt,
        Instant decidedAt,
        String decidedBy,
        String reason) {

    public static CreditRequestDTO from(CreditRequest r) {
        return new CreditRequestDTO(r.getReference(), r.getCustomerId(), r.getAmount(),
                r.getDurationMonths(), r.getChannel(), r.getStatus(), r.getCreatedAt(),
                r.getDecidedAt(), r.getDecidedBy(), r.getReason());
    }
}
