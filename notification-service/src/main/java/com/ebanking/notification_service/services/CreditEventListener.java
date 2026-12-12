package com.ebanking.notification_service.services;

import com.ebanking.notification_service.entities.Notification;
import com.ebanking.notification_service.events.CreditEvent;
import com.ebanking.notification_service.repositories.NotificationRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class CreditEventListener {

    private static final Logger log = LoggerFactory.getLogger(CreditEventListener.class);

    private final NotificationRepository repository;

    public CreditEventListener(NotificationRepository repository) {
        this.repository = repository;
    }

    @KafkaListener(topics = "credit-events", groupId = "notifications")
    public void onEvent(CreditEvent event) {
        // The event carries everything needed: no call back to credit-service.
        if (!"DECIDED".equals(event.type())) {
            return;
        }

        String outcome = "APPROVED".equals(event.status()) ? "approved" : "rejected";
        String message = "Your credit request " + event.reference() + " was " + outcome + ": " + event.reason();

        try {
            repository.save(new Notification(event.eventId(), event.customerId(), event.reference(), message));
        } catch (DataIntegrityViolationException duplicate) {
            // Same eventId already stored: this event was delivered twice.
            log.info("Event {} already processed, skipped", event.eventId());
        }
    }
}
