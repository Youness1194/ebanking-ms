package com.ebanking.credit_service.events;

import com.ebanking.credit_service.entities.CreditRequest;
import com.ebanking.credit_service.entities.CreditRequest.Channel;
import com.ebanking.credit_service.entities.CreditRequest.Status;

import java.time.Instant;
import java.util.UUID;

/** What other services learn about a credit request. eventId lets a consumer ignore a replay. */
public record CreditEvent(
        String eventId,
        Type type,
        String reference,
        Long customerId,
        Status status,
        String reason,
        Channel channel,
        Instant occurredAt) {

    public enum Type { SUBMITTED, DECIDED }

    public static CreditEvent of(Type type, CreditRequest r) {
        return new CreditEvent(UUID.randomUUID().toString(), type, r.getReference(), r.getCustomerId(),
                r.getStatus(), r.getReason(), r.getChannel(), Instant.now());
    }
}
