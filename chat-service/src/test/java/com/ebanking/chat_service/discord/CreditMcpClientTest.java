package com.ebanking.chat_service.discord;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CreditMcpClientTest {

    @Test
    void aJsonEncodedStringBecomesPlainText() {
        assertEquals("CR-1: 10 over 12 months\nCR-2: 5", CreditMcpClient.clean("\"CR-1: 10 over 12 months\\nCR-2: 5\""));
    }

    @Test
    void plainTextIsLeftAlone() {
        assertEquals("already plain", CreditMcpClient.clean("already plain"));
    }
}
