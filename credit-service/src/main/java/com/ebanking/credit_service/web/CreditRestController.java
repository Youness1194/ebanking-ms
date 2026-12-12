package com.ebanking.credit_service.web;

import com.ebanking.credit_service.dtos.*;
import com.ebanking.credit_service.entities.CreditRequest.Channel;
import com.ebanking.credit_service.entities.CreditRequest.Status;
import com.ebanking.credit_service.services.CreditService;
import com.ebanking.credit_service.services.DiscordLinkService;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/credits")
@Tag(name = "Credits", description = "Credit requests and their review")
public class CreditRestController {

    private final CreditService service;
    private final DiscordLinkService discord;

    public CreditRestController(CreditService service, DiscordLinkService discord) {
        this.service = service;
        this.discord = discord;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreditRequestDTO submit(@Valid @RequestBody CreateCreditRequest body, @AuthenticationPrincipal Jwt jwt) {
        // The client comes from the token, never from the request body.
        return service.submit(customerId(jwt), body.amount(), body.durationMonths(), Channel.WEB);
    }

    // The client proves who they are with the web login, then types this code in Discord.
    @PostMapping("/discord/link-code")
    public DiscordCode discordLinkCode(@AuthenticationPrincipal Jwt jwt) {
        return new DiscordCode(discord.createCode(customerId(jwt)));
    }

    public record DiscordCode(String code) {
    }

    @GetMapping("/me")
    public List<CreditRequestDTO> mine(@AuthenticationPrincipal Jwt jwt) {
        return service.mine(customerId(jwt));
    }

    @GetMapping("/stats")
    public CreditStatsDTO stats(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.stats(from, to);
    }

    @GetMapping
    public List<CreditRequestDTO> list(@RequestParam(required = false) Status status) {
        return service.list(status);
    }

    @GetMapping("/{reference}")
    public CreditRequestDTO get(@PathVariable String reference, @AuthenticationPrincipal Jwt jwt) {
        CreditRequestDTO request = service.get(reference);

        if (!isAdvisor(jwt) && !request.customerId().equals(customerId(jwt))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not your credit request");
        }
        return request;
    }

    @PostMapping("/{reference}/decision")
    public CreditRequestDTO decide(
            @PathVariable String reference,
            @Valid @RequestBody DecisionRequest body,
            @AuthenticationPrincipal Jwt jwt) {
        return service.decide(reference, body.approved(), body.reason(), jwt.getClaimAsString("preferred_username"));
    }

    private static boolean isAdvisor(Jwt jwt) {
        List<String> roles = jwt.getClaimAsStringList("roles");
        return roles != null && roles.contains("ADVISOR");
    }

    private static Long customerId(Jwt jwt) {
        Number claim = jwt.getClaim("customerId");

        if (claim == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No customer is linked to this user");
        }
        return claim.longValue();
    }
}
