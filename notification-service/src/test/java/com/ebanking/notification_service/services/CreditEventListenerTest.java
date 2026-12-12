package com.ebanking.notification_service.services;

import com.ebanking.notification_service.entities.Notification;
import com.ebanking.notification_service.events.CreditEvent;
import com.ebanking.notification_service.repositories.NotificationRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CreditEventListenerTest {

    private NotificationRepository repository;
    private CreditEventListener listener;

    @BeforeEach
    void setUp() {
        repository = mock(NotificationRepository.class);
        listener = new CreditEventListener(repository);
    }

    private CreditEvent event(String type, String status) {
        return new CreditEvent("evt-1", type, "CR-1", 7L, status, "Stable income", Instant.now());
    }

    @Test
    void submittedEventsAreIgnored() {
        listener.onEvent(event("SUBMITTED", "PENDING"));

        verify(repository, never()).save(any());
    }

    @Test
    void decisionBecomesANotificationForThatClient() {
        listener.onEvent(event("DECIDED", "APPROVED"));

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(repository).save(saved.capture());
        assertEquals(7L, saved.getValue().getCustomerId());
        assertEquals("evt-1", saved.getValue().getEventId());
        assertEquals("Your credit request CR-1 was approved: Stable income", saved.getValue().getMessage());
    }

    @Test
    void rejectionSaysRejected() {
        listener.onEvent(event("DECIDED", "REJECTED"));

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(repository).save(saved.capture());
        assertTrue(saved.getValue().getMessage().contains("was rejected"));
    }

    @Test
    void aReplayedEventIsSkippedWithoutError() {
        when(repository.save(any())).thenThrow(new DataIntegrityViolationException("duplicate eventId"));

        assertDoesNotThrow(() -> listener.onEvent(event("DECIDED", "APPROVED")));
    }
}
