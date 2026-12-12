package com.ebanking.notification_service.web;

import com.ebanking.notification_service.dtos.NotificationDTO;
import com.ebanking.notification_service.repositories.NotificationRepository;

import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
@Tag(name = "Notifications", description = "Notifications for the signed-in client")
public class NotificationRestController {

    private final NotificationRepository repository;

    public NotificationRestController(NotificationRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/me")
    public List<NotificationDTO> mine(@AuthenticationPrincipal Jwt jwt) {
        Number claim = jwt.getClaim("customerId");

        if (claim == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No customer is linked to this user");
        }
        return repository.findByCustomerIdOrderByCreatedAtDesc(claim.longValue())
                .stream().map(NotificationDTO::from).toList();
    }
}
