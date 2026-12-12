package com.ebanking.credit_service.repositories;

import com.ebanking.credit_service.entities.DiscordLink;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DiscordLinkRepository extends JpaRepository<DiscordLink, String> {
}
