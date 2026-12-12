package com.ebanking.notification_service.entities;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "notifications")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Unique: Kafka delivers at least once, so the same event can arrive twice. The database refuses the copy.
    @Column(nullable = false, unique = true, updatable = false)
    private String eventId;

    @Column(nullable = false, updatable = false)
    private Long customerId;

    @Column(nullable = false, updatable = false)
    private String reference;

    @Column(nullable = false, updatable = false, length = 700)
    private String message;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected Notification() {
    }

    public Notification(String eventId, Long customerId, String reference, String message) {
        this.eventId = eventId;
        this.customerId = customerId;
        this.reference = reference;
        this.message = message;
    }

    public String getEventId() { return eventId; }
    public Long getCustomerId() { return customerId; }
    public String getReference() { return reference; }
    public String getMessage() { return message; }
    public Instant getCreatedAt() { return createdAt; }
}
