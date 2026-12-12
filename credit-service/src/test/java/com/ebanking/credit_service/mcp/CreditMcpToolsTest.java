package com.ebanking.credit_service.mcp;

import com.ebanking.credit_service.dtos.CreditRequestDTO;
import com.ebanking.credit_service.entities.CreditRequest.Channel;
import com.ebanking.credit_service.entities.CreditRequest.Status;
import com.ebanking.credit_service.repositories.DiscordLinkRepository;
import com.ebanking.credit_service.services.CreditService;
import com.ebanking.credit_service.services.DiscordLinkService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CreditMcpToolsTest {

    private CreditService credits;
    private DiscordLinkService links;
    private CreditMcpTools tools;

    @BeforeEach
    void setUp() {
        credits = mock(CreditService.class);
        links = new DiscordLinkService(mock(DiscordLinkRepository.class));
        tools = new CreditMcpTools(credits, links);
    }

    @Test
    void anUnlinkedDiscordUserCannotSubmit() {
        String answer = tools.submit_credit_request("discord-1", 5000, 12);

        assertTrue(answer.contains("not linked"));
        verifyNoInteractions(credits);
    }

    @Test
    void aCodeWorksOnceAndThenTheUserIsLinked() {
        String code = links.createCode(7L);

        assertTrue(links.link(code, "discord-1").isPresent());
        assertTrue(links.link(code, "discord-2").isEmpty());
    }

    @Test
    void aWrongCodeIsRefused() {
        assertTrue(tools.link_discord("NOPE00", "discord-1").contains("invalid"));
    }

    @Test
    void aLinkedUserSubmitsForTheirOwnCustomerWithTheDiscordChannel() {
        DiscordLinkRepository repo = mock(DiscordLinkRepository.class);
        when(repo.findById("discord-1")).thenReturn(java.util.Optional.of(
                new com.ebanking.credit_service.entities.DiscordLink("discord-1", 7L)));
        tools = new CreditMcpTools(credits, new DiscordLinkService(repo));
        when(credits.submit(eq(7L), any(), anyInt(), eq(Channel.DISCORD))).thenReturn(new CreditRequestDTO(
                "CR-1", 7L, BigDecimal.TEN, 12, Channel.DISCORD, Status.PENDING, Instant.now(), null, null, null));

        assertTrue(tools.submit_credit_request("discord-1", 5000, 12).contains("CR-1"));
        assertTrue(tools.submit_credit_request("discord-1", 0, 12).contains("at least 1"));
    }
}
