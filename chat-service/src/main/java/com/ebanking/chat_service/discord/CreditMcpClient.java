package com.ebanking.chat_service.discord;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Calls the credit-service MCP tools. The only place in chat-service that knows about MCP. */
@Component
@ConditionalOnProperty(name = "app.discord.enabled", havingValue = "true")
public class CreditMcpClient {

    // The starter builds one client per configured connection; we configured one ("credit").
    private final McpSyncClient client;

    public CreditMcpClient(List<McpSyncClient> clients) {
        this.client = clients.get(0);
    }

    public String link(String discordUserId, String code) {
        return call("link_discord", Map.of("code", code, "discordUserId", discordUserId));
    }

    public String submit(String discordUserId, double amount, int durationMonths) {
        return call("submit_credit_request",
                Map.of("discordUserId", discordUserId, "amount", amount, "durationMonths", durationMonths));
    }

    public String status(String discordUserId) {
        return call("get_my_requests", Map.of("discordUserId", discordUserId));
    }

    private String call(String tool, Map<String, Object> arguments) {
        McpSchema.CallToolResult result = client.callTool(
                McpSchema.CallToolRequest.builder().name(tool).arguments(arguments).build());

        String text = result.content().stream()
                .filter(McpSchema.TextContent.class::isInstance)
                .map(c -> ((McpSchema.TextContent) c).text())
                .collect(Collectors.joining("\n"));

        return clean(text);
    }

    // A String returned by a Spring AI tool arrives JSON-encoded ("text with \\n"): undo that.
    static String clean(String text) {
        if (text.length() >= 2 && text.startsWith("\"") && text.endsWith("\"")) {
            text = text.substring(1, text.length() - 1).replace("\\n", "\n").replace("\\\"", "\"");
        }
        return text;
    }
}
