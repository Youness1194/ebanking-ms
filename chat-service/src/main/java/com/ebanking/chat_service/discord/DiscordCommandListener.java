package com.ebanking.chat_service.discord;

import com.ebanking.chat_service.services.ChatService;

import jakarta.annotation.PreDestroy;

import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Component
@ConditionalOnProperty(name = "app.discord.enabled", havingValue = "true")
public class DiscordCommandListener extends ListenerAdapter {

    private final ChatService chatService;
    private final CreditMcpClient credits;
    private final String guildId;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public DiscordCommandListener(
            ChatService chatService,
            CreditMcpClient credits,
            @Value("${app.discord.guild-id}") String guildId) {
        this.chatService = chatService;
        this.credits = credits;
        this.guildId = guildId;
    }

    @Override
    public void onSlashCommandInteraction(
            SlashCommandInteractionEvent event) {
        if (event.getGuild() == null ||
                !event.getGuild().getId().equals(guildId)) {
            event.reply(
                    "This command is only available in the configured test server.").setEphemeral(true).queue();
            return;
        }

        switch (event.getName()) {
            case "ask" -> ask(event);
            case "link" -> bank(event, () -> credits.link(
                    event.getUser().getId(), event.getOption("code", OptionMapping::getAsString)));
            case "credit" -> recap(event);
            case "status" -> bank(event, () -> credits.status(event.getUser().getId()));
            default -> {
            }
        }
    }

    // /credit only shows a recap with two buttons: nothing is submitted until the user presses Confirm.
    // The button ids carry everything needed (and who may press), so the bot keeps no state:
    // an abandoned recap simply stays unanswered and creates no request.
    private void recap(SlashCommandInteractionEvent event) {
        double amount = event.getOption("amount", OptionMapping::getAsDouble);
        int months = event.getOption("months", OptionMapping::getAsInt);

        if (amount < 1 || months < 1 || months > 360) {
            event.reply("The amount must be at least 1 and the duration between 1 and 360 months.")
                    .setEphemeral(true).queue();
            return;
        }
        String user = event.getUser().getId();

        event.reply("Please confirm your credit request:\n**" + amount + " MAD** over **" + months + " months**.")
                .setEphemeral(true)
                .addComponents(ActionRow.of(
                        Button.success("credit-confirm:" + user + ":" + amount + ":" + months, "Confirm"),
                        Button.danger("credit-cancel:" + user, "Cancel")))
                .queue();
    }

    @Override
    public void onButtonInteraction(ButtonInteractionEvent event) {
        String[] id = event.getComponentId().split(":");

        if (!id[0].startsWith("credit-")) {
            return;
        }
        if (!event.getUser().getId().equals(id[1])) {
            event.reply("This confirmation belongs to someone else.").setEphemeral(true).queue();
            return;
        }
        if (id[0].equals("credit-cancel")) {
            event.editMessage("Request cancelled. Nothing was submitted.")
                    .setComponents(Collections.emptyList()).queue();
            return;
        }
        double amount = Double.parseDouble(id[2]);
        int months = Integer.parseInt(id[3]);

        // The buttons disappear at once, so a double click cannot submit twice.
        event.editMessage("Submitting your request...")
                .setComponents(Collections.emptyList())
                .queue(hook -> executor.execute(() -> {
                    String reply;
                    try {
                        reply = credits.submit(id[1], amount, months);
                    } catch (Exception ex) {
                        reply = "The banking service is unavailable. Nothing was submitted, please try again later.";
                    }
                    hook.editOriginal(reply).queue();
                }));
    }

    // /link and /status: run an MCP call off the Discord thread and show its text, only to the user.
    private void bank(SlashCommandInteractionEvent event, java.util.function.Supplier<String> call) {
        event.deferReply(true).queue(hook -> executor.execute(() -> {
            String reply;
            try {
                reply = call.get();
            } catch (Exception ex) {
                reply = "The banking service is unavailable. Please try again later.";
            }
            hook.editOriginal(reply)
                    .setAllowedMentions(Collections.emptyList())
                    .queue();
        }));
    }

    private void ask(SlashCommandInteractionEvent event) {
        String question = event.getOption(
                "question",
                OptionMapping::getAsString);

        if (question == null || question.isBlank()) {
            event.reply("Please enter a question.")
                    .setEphemeral(true)
                    .queue();
            return;
        }

        if (question.length() > 1000) {
            event.reply("Questions must be under 1000 characters.")
                    .setEphemeral(true)
                    .queue();
            return;
        }

        event.deferReply(true).queue(hook -> {

            executor.execute(() -> {
                String reply;

                try {
                    reply = chatService.chat(question).reply();

                    if (reply == null || reply.isBlank()) {
                        reply = "I couldn't generate an answer.";
                    }

                } catch (Exception ex) {
                    reply = "The local AI assistant is unavailable. "
                            + "Please try again later.";
                }

                if (reply.length() > 1900) {
                    reply = reply.substring(0, 1900) + "...";
                }

                hook.editOriginal(reply)
                        .setAllowedMentions(Collections.emptyList())
                        .queue();
            });

        });
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }
}
