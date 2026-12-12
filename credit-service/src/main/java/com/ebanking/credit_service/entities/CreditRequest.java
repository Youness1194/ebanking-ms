package com.ebanking.credit_service.entities;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "credit_requests")
public class CreditRequest {

    public enum Status { PENDING, APPROVED, REJECTED }

    public enum Channel { WEB, TELEGRAM }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, updatable = false)
    private String reference;

    @Column(nullable = false, updatable = false)
    private Long customerId;

    @Column(nullable = false, updatable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, updatable = false)
    private int durationMonths;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Channel channel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.PENDING;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    private Instant decidedAt;

    private String decidedBy;

    @Column(length = 500)
    private String reason;

    // Two advisors deciding at the same moment: the second save fails instead of overwriting.
    @Version
    private Long version;

    protected CreditRequest() {
    }

    public CreditRequest(Long customerId, BigDecimal amount, int durationMonths, Channel channel) {
        this.reference = "CR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        this.customerId = customerId;
        this.amount = amount;
        this.durationMonths = durationMonths;
        this.channel = channel;
    }

    /** A request is decided once: only PENDING can become APPROVED or REJECTED. */
    public void decide(boolean approved, String reason, String advisor) {
        if (status != Status.PENDING) {
            throw new IllegalStateException("Request " + reference + " is already " + status);
        }
        this.status = approved ? Status.APPROVED : Status.REJECTED;
        this.reason = reason;
        this.decidedBy = advisor;
        this.decidedAt = Instant.now();
    }

    public String getReference() { return reference; }
    public Long getCustomerId() { return customerId; }
    public BigDecimal getAmount() { return amount; }
    public int getDurationMonths() { return durationMonths; }
    public Channel getChannel() { return channel; }
    public Status getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getDecidedAt() { return decidedAt; }
    public String getDecidedBy() { return decidedBy; }
    public String getReason() { return reason; }
}
