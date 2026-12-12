package com.ebanking.credit_service.entities;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class CreditRequestTest {

    private CreditRequest pending() {
        return new CreditRequest(1L, new BigDecimal("5000.00"), 12, CreditRequest.Channel.WEB);
    }

    @Test
    void newRequestIsPending() {
        CreditRequest request = pending();

        assertEquals(CreditRequest.Status.PENDING, request.getStatus());
        assertTrue(request.getReference().startsWith("CR-"));
        assertNull(request.getDecidedAt());
    }

    @Test
    void decisionRecordsWhoWhenAndWhy() {
        CreditRequest request = pending();

        request.decide(false, "Income too low", "advisor");

        assertEquals(CreditRequest.Status.REJECTED, request.getStatus());
        assertEquals("advisor", request.getDecidedBy());
        assertEquals("Income too low", request.getReason());
        assertNotNull(request.getDecidedAt());
    }

    @Test
    void aRequestCanOnlyBeDecidedOnce() {
        CreditRequest request = pending();
        request.decide(true, "OK", "advisor");

        assertThrows(IllegalStateException.class, () -> request.decide(false, "Changed my mind", "other"));
        assertEquals(CreditRequest.Status.APPROVED, request.getStatus());
    }
}
