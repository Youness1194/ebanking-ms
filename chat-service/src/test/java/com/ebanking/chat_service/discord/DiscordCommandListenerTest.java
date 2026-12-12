package com.ebanking.chat_service.discord;

import com.ebanking.chat_service.services.ChatService;

import net.dv8tion.jda.api.components.MessageTopLevelComponent;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.buttons.ButtonStyle;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.interactions.InteractionHook;
import net.dv8tion.jda.api.requests.restaction.WebhookMessageEditAction;
import net.dv8tion.jda.api.requests.restaction.interactions.MessageEditCallbackAction;
import net.dv8tion.jda.api.requests.restaction.interactions.ReplyCallbackAction;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SuppressWarnings({"unchecked", "rawtypes"})
class DiscordCommandListenerTest {

    private static final String GUILD_ID = "guild-1";
    private static final String USER_ID = "user-1";

    private CreditMcpClient credits;
    private DiscordCommandListener listener;

    private SlashCommandInteractionEvent slashEvent;
    private ButtonInteractionEvent buttonEvent;
    private ReplyCallbackAction replyAction;

    private final AtomicReference<MessageTopLevelComponent> recapComponent = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        credits = mock(CreditMcpClient.class);
        listener = new DiscordCommandListener(mock(ChatService.class), credits, GUILD_ID);

        slashEvent = mock(SlashCommandInteractionEvent.class);
        buttonEvent = mock(ButtonInteractionEvent.class);
        replyAction = mock(ReplyCallbackAction.class);
    }

    @AfterEach
    void tearDown() {
        listener.shutdown();
    }

    @Test
    void creditShowsRecapWithConfirmAndCancelWithoutSubmitting() {
        stubCreditCommand(5000.0, 24);
        stubSlashReply();

        when(replyAction.addComponents(any(MessageTopLevelComponent[].class)))
                .thenAnswer(invocation -> {
                    Object argument = invocation.getArgument(0);
                    // Mockito hands a varargs call over as its first element, not as the array.
                    recapComponent.set(argument instanceof MessageTopLevelComponent[]
                            ? ((MessageTopLevelComponent[]) argument)[0]
                            : (MessageTopLevelComponent) argument);
                    return replyAction;
                });

        listener.onSlashCommandInteraction(slashEvent);

        verify(slashEvent).reply("Please confirm your credit request:\n**5000.0 MAD** over **24 months**.");
        verify(replyAction).setEphemeral(true);
        verify(replyAction).queue();

        List<Button> buttons = ((ActionRow) recapComponent.get()).getButtons();
        assertEquals(2, buttons.size());
        assertEquals("credit-confirm:" + USER_ID + ":5000.0:24", buttons.get(0).getCustomId());
        assertEquals("Confirm", buttons.get(0).getLabel());
        assertEquals(ButtonStyle.SUCCESS, buttons.get(0).getStyle());
        assertEquals("credit-cancel:" + USER_ID, buttons.get(1).getCustomId());
        assertEquals("Cancel", buttons.get(1).getLabel());
        assertEquals(ButtonStyle.DANGER, buttons.get(1).getStyle());

        verify(credits, never()).submit(anyString(), anyDouble(), anyInt());
    }

    @Test
    void creditRejectsInvalidAmountWithoutShowingButtons() {
        stubCreditCommand(0.0, 24);
        stubSlashReply();

        listener.onSlashCommandInteraction(slashEvent);

        verify(slashEvent).reply("The amount must be at least 1 and the duration between 1 and 360 months.");
        verify(replyAction).setEphemeral(true);
        verify(replyAction, never()).addComponents(any(MessageTopLevelComponent[].class));
        verify(credits, never()).submit(anyString(), anyDouble(), anyInt());
    }

    @Test
    void creditRejectsDurationOver360Months() {
        stubCreditCommand(5000.0, 361);
        stubSlashReply();

        listener.onSlashCommandInteraction(slashEvent);

        verify(slashEvent).reply("The amount must be at least 1 and the duration between 1 and 360 months.");
        verify(replyAction, never()).addComponents(any(MessageTopLevelComponent[].class));
        verify(credits, never()).submit(anyString(), anyDouble(), anyInt());
    }

    @Test
    void confirmSubmitsTheRecappedRequest() {
        stubButton("credit-confirm:" + USER_ID + ":5000.0:24", USER_ID);
        when(credits.submit(USER_ID, 5000.0, 24)).thenReturn("Request CR-1 submitted.");

        MessageEditCallbackAction editAction = mock(MessageEditCallbackAction.class);
        when(buttonEvent.editMessage("Submitting your request...")).thenReturn(editAction);
        when(editAction.setComponents(anyCollection())).thenReturn(editAction);

        InteractionHook hook = mock(InteractionHook.class);
        @SuppressWarnings("unchecked")
        WebhookMessageEditAction<Message> hookEdit = mock(WebhookMessageEditAction.class);
        when(hook.editOriginal("Request CR-1 submitted.")).thenReturn(hookEdit);

        doAnswer(invocation -> {
            Consumer<InteractionHook> callback = invocation.getArgument(0);
            callback.accept(hook);
            return null;
        }).when(editAction).queue(any(Consumer.class));

        listener.onButtonInteraction(buttonEvent);

        verify(editAction).setComponents(Collections.emptyList());
        verify(credits, timeout(2000)).submit(USER_ID, 5000.0, 24);
        verify(hook, timeout(2000)).editOriginal("Request CR-1 submitted.");
        verify(hookEdit, timeout(2000)).queue();
    }

    @Test
    void cancelEditsTheMessageWithoutSubmitting() {
        stubButton("credit-cancel:" + USER_ID, USER_ID);

        MessageEditCallbackAction editAction = mock(MessageEditCallbackAction.class);
        when(buttonEvent.editMessage("Request cancelled. Nothing was submitted.")).thenReturn(editAction);
        when(editAction.setComponents(anyCollection())).thenReturn(editAction);

        listener.onButtonInteraction(buttonEvent);

        verify(editAction).setComponents(Collections.emptyList());
        verify(editAction).queue();
        verify(credits, never()).submit(anyString(), anyDouble(), anyInt());
    }

    @Test
    void anotherUsersButtonPressIsRejectedWithoutSubmitting() {
        stubButton("credit-confirm:" + USER_ID + ":5000.0:24", "someone-else");
        when(buttonEvent.reply(anyString())).thenReturn(replyAction);
        when(replyAction.setEphemeral(true)).thenReturn(replyAction);

        listener.onButtonInteraction(buttonEvent);

        verify(buttonEvent).reply("This confirmation belongs to someone else.");
        verify(replyAction).setEphemeral(true);
        verify(buttonEvent, never()).editMessage(anyString());
        verify(credits, never()).submit(anyString(), anyDouble(), anyInt());
    }

    @Test
    void unrelatedButtonsAreIgnored() {
        when(buttonEvent.getComponentId()).thenReturn("some-other-button");

        listener.onButtonInteraction(buttonEvent);

        verify(buttonEvent, never()).reply(anyString());
        verify(buttonEvent, never()).editMessage(anyString());
        verify(credits, never()).submit(anyString(), anyDouble(), anyInt());
    }

    private void stubCreditCommand(double amount, int months) {
        Guild guild = mock(Guild.class);
        when(guild.getId()).thenReturn(GUILD_ID);
        when(slashEvent.getGuild()).thenReturn(guild);
        when(slashEvent.getName()).thenReturn("credit");

        User user = mock(User.class);
        when(user.getId()).thenReturn(USER_ID);
        when(slashEvent.getUser()).thenReturn(user);

        when(slashEvent.getOption(eq("amount"), any(Function.class))).thenReturn(amount);
        when(slashEvent.getOption(eq("months"), any(Function.class))).thenReturn(months);
    }

    private void stubSlashReply() {
        when(slashEvent.reply(anyString())).thenReturn(replyAction);
        when(replyAction.setEphemeral(true)).thenReturn(replyAction);
    }

    private void stubButton(String componentId, String pressingUserId) {
        when(buttonEvent.getComponentId()).thenReturn(componentId);

        User user = mock(User.class);
        when(user.getId()).thenReturn(pressingUserId);
        when(buttonEvent.getUser()).thenReturn(user);
    }
}
