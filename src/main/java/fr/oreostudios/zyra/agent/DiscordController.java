package fr.oreostudios.zyra.agent;

import com.fasterxml.jackson.databind.JsonNode;
import fr.oreostudios.zyra.generation.PackStore;
import fr.oreostudios.zyra.security.Caller;
import jakarta.annotation.PreDestroy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.Future;
import org.slf4j.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * The bot acknowledges /ask at once, or passes on a message of its support channel, and hands it over. ZYRA then fills in the reply itself, because
 * an answer can take longer than the bot's HTTP client waits and may carry a ZIP that client cannot send.
 */
@RestController
@Profile("ai")
@RequestMapping("/api/v1/discord")
class DiscordController {
    private static final Logger LOG = LoggerFactory.getLogger(DiscordController.class);
    private final AgentService agent;
    private final PackStore packs;
    private final DiscordReplies replies;
    private final ExecutorService background = Executors.newVirtualThreadPerTaskExecutor();

    DiscordController(AgentService agent, PackStore packs, DiscordReplies replies) {
        this.agent = agent;
        this.packs = packs;
        this.replies = replies;
    }

    /** @param token the interaction's own token: it can only edit this one reply and expires after 15 minutes */
    record Interaction(@NotNull @Pattern(regexp = "\\d{5,25}") String application, @NotNull @Pattern(regexp = "[A-Za-z0-9_.-]{20,400}") String token,
                       @NotNull @Pattern(regexp = "\\d{5,25}") String channel, @NotBlank @Size(max = 6000) String question,
                       @Size(max = 1000) String attachment) {}

    @PostMapping("/ask")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void ask(@RequestAttribute(Caller.ATTRIBUTE) Caller caller, @Valid @RequestBody Interaction interaction) {
        background.execute(() -> answer(caller.owner(), interaction));
    }

    /** @param token the bot's own token, only used for the replies to this one message and never stored
     *  @param event the MESSAGE_CREATE event as Discord sent it */
    record ChatMessage(@NotNull @Pattern(regexp = "[A-Za-z0-9_.-]{20,400}") String token, @NotNull JsonNode event) {}

    @PostMapping("/message")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void message(@RequestAttribute(Caller.ATTRIBUTE) Caller caller, @Valid @RequestBody ChatMessage chat) {
        DiscordMessage.of(chat.event().path("d")).ifPresent(message -> background.execute(() -> answer(caller.owner(), message, chat.token())));
    }

    void answer(UUID owner, Interaction interaction) {
        respond(owner, interaction.channel(), interaction.question(), interaction.attachment(),
                DiscordReplies.Target.interaction(interaction.application(), interaction.token()), null);
    }

    void answer(UUID owner, DiscordMessage message, String bot) {
        var target = DiscordReplies.Target.message(message.channel(), message.id(), bot);
        var typing = new CompletableFuture<Future<?>>();
        try {
            respond(owner, message.channel(), message.text(), message.attachment(), target, () -> typing.complete(background.submit(() -> type(target))));
        } finally {
            if (typing.isDone()) typing.join().cancel(true);
        }
    }

    /** @param accepted null for a command, which always gets an answer. In a chat it runs once the message turns out to need one. */
    private void respond(UUID owner, String channel, String question, String attachment, DiscordReplies.Target target, Runnable accepted) {
        try {
            if (attachment != null && !attachment.isBlank()) question += "\n" + replies.attachment(attachment);
            // One conversation per user and channel, so "make it stronger" works without any extra option.
            var conversation = UUID.nameUUIDFromBytes(channel.getBytes(StandardCharsets.UTF_8));
            var reply = accepted == null ? agent.ask(owner, conversation, question) : agent.chat(owner, conversation, question, accepted).orElse(null);
            if (reply == null) return;
            byte[] zip = reply.pack() == null ? null : packs.zip(owner, reply.pack().id()).orElse(null);
            replies.send(target, reply.message(), zip == null ? null : reply.pack().name() + ".zip", zip);
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            LOG.error("Could not answer a Discord question: {}", DiscordReplies.reason(e));
            apologise(target, e instanceof AgentService.BusyException ? "I am busy right now, please ask again in a minute."
                    : e instanceof DiscordReplies.AttachmentException ? e.getMessage() : "I could not answer right now, please try again later.");
        }
    }

    private void type(DiscordReplies.Target target) {
        try {
            while (true) {
                replies.typing(target);
                Thread.sleep(8000);
            }
        } catch (InterruptedException | RuntimeException e) {
            // Only decoration: the answer itself reports real problems.
        }
    }

    private void apologise(DiscordReplies.Target target, String text) {
        try {
            replies.send(target, text, null, null);
        } catch (RuntimeException e) {
            LOG.error("Discord refused the reply: {}", DiscordReplies.reason(e));
        }
    }

    @PreDestroy void stop() {
        background.shutdownNow();
    }
}
