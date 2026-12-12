package com.ebanking.credit_service.services;

import com.ebanking.credit_service.entities.DiscordLink;
import com.ebanking.credit_service.repositories.DiscordLinkRepository;

import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class DiscordLinkService {

    private static final Duration CODE_LIFETIME = Duration.ofMinutes(10);
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // no 0/O, 1/I
    private static final SecureRandom RANDOM = new SecureRandom();

    private record PendingCode(Long customerId, Instant expiresAt) {
    }

    // ponytail: codes live in memory, so a restart cancels pending codes (the client just asks for a new one).
    private final Map<String, PendingCode> codes = new ConcurrentHashMap<>();

    private final DiscordLinkRepository links;

    public DiscordLinkService(DiscordLinkRepository links) {
        this.links = links;
    }

    /** Called by a logged-in client from the web app: returns a short code to type in Discord. */
    public String createCode(Long customerId) {
        codes.values().removeIf(c -> c.expiresAt().isBefore(Instant.now()));

        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        codes.put(code.toString(), new PendingCode(customerId, Instant.now().plus(CODE_LIFETIME)));
        return code.toString();
    }

    /** Called through MCP when the Discord user types /link. A code works once. */
    public Optional<Long> link(String code, String discordUserId) {
        PendingCode pending = codes.remove(code.trim().toUpperCase());

        if (pending == null || pending.expiresAt().isBefore(Instant.now())) {
            return Optional.empty();
        }
        links.save(new DiscordLink(discordUserId, pending.customerId()));
        return Optional.of(pending.customerId());
    }

    public Optional<Long> customerOf(String discordUserId) {
        return links.findById(discordUserId).map(DiscordLink::getCustomerId);
    }
}
