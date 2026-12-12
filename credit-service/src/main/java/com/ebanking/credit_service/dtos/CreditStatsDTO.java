package com.ebanking.credit_service.dtos;

/** averageDecisionHours is null while nothing has been decided in the period. */
public record CreditStatsDTO(long pending, long approved, long rejected, Double averageDecisionHours) {
}
