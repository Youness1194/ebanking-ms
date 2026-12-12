package com.ebanking.notification_service.events;

import java.time.Instant;

/**
 * The consumer's own copy of the event published by credit-service: only the fields it uses.
 * Unknown fields in the message are ignored; type and status stay Strings so a new value cannot break us.
 */
public record CreditEvent(
        String eventId,
        String type,
        String reference,
        Long customerId,
        String status,
        String reason,
        Instant occurredAt) {
}
