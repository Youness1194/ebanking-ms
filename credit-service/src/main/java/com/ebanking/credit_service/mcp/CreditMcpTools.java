package com.ebanking.credit_service.mcp;

import com.ebanking.credit_service.dtos.CreditRequestDTO;
import com.ebanking.credit_service.entities.CreditRequest.Channel;
import com.ebanking.credit_service.services.CreditService;
import com.ebanking.credit_service.services.DiscordLinkService;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The tools offered to MCP clients. Only a token with the BOT role reaches them (SecurityConfig).
 * The bot is trusted to pass the real Discord user id; a tool never takes a customerId from its caller.
 * Tools answer with plain sentences instead of throwing, so the bot can show the text as it is.
 */
@Component
public class CreditMcpTools {

    private final CreditService credits;
    private final DiscordLinkService links;

    public CreditMcpTools(CreditService credits, DiscordLinkService links) {
        this.credits = credits;
        this.links = links;
    }

    @Tool(description = "Link a Discord account to a bank customer using the code shown in the web app")
    public String link_discord(
            @ToolParam(description = "The 6-character code from the web app") String code,
            @ToolParam(description = "The Discord user id") String discordUserId) {
        return links.link(code, discordUserId).isPresent()
                ? "Your Discord account is now linked to your bank profile."
                : "This code is invalid or expired. Ask for a new one in the web app.";
    }

    @Tool(description = "Submit a credit request for the customer linked to this Discord user")
    public String submit_credit_request(
            @ToolParam(description = "The Discord user id") String discordUserId,
            @ToolParam(description = "Amount requested, at least 1") double amount,
            @ToolParam(description = "Duration in months, from 1 to 360") int durationMonths) {
        Optional<Long> customerId = links.customerOf(discordUserId);

        if (customerId.isEmpty()) {
            return NOT_LINKED;
        }
        if (amount < 1 || durationMonths < 1 || durationMonths > 360) {
            return "The amount must be at least 1 and the duration between 1 and 360 months.";
        }
        CreditRequestDTO created = credits.submit(
                customerId.get(), BigDecimal.valueOf(amount), durationMonths, Channel.DISCORD);
        return "Request " + created.reference() + " submitted. An advisor will review it.";
    }

    @Tool(description = "List the credit requests and their status for the customer linked to this Discord user")
    public String get_my_requests(@ToolParam(description = "The Discord user id") String discordUserId) {
        Optional<Long> customerId = links.customerOf(discordUserId);

        if (customerId.isEmpty()) {
            return NOT_LINKED;
        }
        List<CreditRequestDTO> mine = credits.mine(customerId.get());

        if (mine.isEmpty()) {
            return "You have no credit request yet.";
        }
        return mine.stream()
                .limit(10)
                .map(r -> r.reference() + ": " + r.amount() + " over " + r.durationMonths() + " months, "
                        + r.status() + (r.reason() == null ? "" : " (" + r.reason() + ")"))
                .collect(Collectors.joining("\n"));
    }

    private static final String NOT_LINKED = "Your Discord account is not linked yet. "
            + "Get a code in the web app (Credit page), then use /link.";
}
