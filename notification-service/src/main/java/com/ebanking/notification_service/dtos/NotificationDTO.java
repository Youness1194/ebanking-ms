package com.ebanking.notification_service.dtos;

import com.ebanking.notification_service.entities.Notification;

import java.time.Instant;

public record NotificationDTO(String reference, String message, Instant createdAt) {

    public static NotificationDTO from(Notification n) {
        return new NotificationDTO(n.getReference(), n.getMessage(), n.getCreatedAt());
    }
}
