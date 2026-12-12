package com.ebanking.credit_service.entities;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Which bank customer a Discord account speaks for. One Discord account, one customer. */
@Entity
@Table(name = "discord_links")
public class DiscordLink {

    @Id
    private String discordUserId;

    private Long customerId;

    protected DiscordLink() {
    }

    public DiscordLink(String discordUserId, Long customerId) {
        this.discordUserId = discordUserId;
        this.customerId = customerId;
    }

    public String getDiscordUserId() { return discordUserId; }
    public Long getCustomerId() { return customerId; }
}
