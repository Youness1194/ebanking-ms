package com.ebanking.chat_service.discord;

import io.modelcontextprotocol.client.transport.customizer.McpSyncHttpClientRequestCustomizer;
import io.modelcontextprotocol.common.McpTransportContext;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.net.http.HttpRequest;
import java.time.Instant;
import java.util.Map;

/**
 * Adds "Authorization: Bearer ..." to every MCP request. The token is the bot's own,
 * obtained from Keycloak with the client credentials grant and reused until shortly before it expires.
 * The MCP client starter picks up a bean of this type by itself.
 */
@Component
public class BotTokenCustomizer implements McpSyncHttpClientRequestCustomizer {

    private final RestClient keycloak = RestClient.create();
    private final String tokenUri;
    private final String clientId;
    private final String clientSecret;

    private String token;
    private Instant expiresAt = Instant.EPOCH;

    public BotTokenCustomizer(
            @Value("${app.bot.token-uri}") String tokenUri,
            @Value("${app.bot.client-id}") String clientId,
            @Value("${app.bot.client-secret}") String clientSecret) {
        this.tokenUri = tokenUri;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    @Override
    public void customize(HttpRequest.Builder builder, String method, URI endpoint, String body,
            McpTransportContext context) {
        builder.header("Authorization", "Bearer " + token());
    }

    private synchronized String token() {
        if (Instant.now().isBefore(expiresAt)) {
            return token;
        }
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);

        Map<String, Object> response = keycloak.post()
                .uri(tokenUri)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });

        token = (String) response.get("access_token");
        expiresAt = Instant.now().plusSeconds(((Number) response.get("expires_in")).longValue() - 30);
        return token;
    }
}
