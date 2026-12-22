package fr.oreostudios.zyra.agent;

import fr.oreostudios.zyra.generation.PackStore;
import fr.oreostudios.zyra.security.Caller;
import jakarta.annotation.PreDestroy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.*;
import org.slf4j.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * The bot acknowledges /ask at once and hands the interaction over. ZYRA then fills in the reply itself, because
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

    void answer(UUID owner, Interaction interaction) {
        try {
            String question = interaction.question();
            if (interaction.attachment() != null && !interaction.attachment().isBlank())
                question += "\n" + replies.attachment(interaction.attachment());
            // One conversation per user and channel, so "make it stronger" works without any extra option.
            var reply = agent.ask(owner, UUID.nameUUIDFromBytes(interaction.channel().getBytes(StandardCharsets.UTF_8)), question);
            byte[] zip = reply.pack() == null ? null : packs.zip(owner, reply.pack().id()).orElse(null);
            replies.send(interaction.application(), interaction.token(), reply.message(), zip == null ? null : reply.pack().name() + ".zip", zip);
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            LOG.error("Could not answer a Discord question: {}", DiscordReplies.reason(e));
            apologise(interaction, e instanceof AgentService.BusyException ? "I am busy right now, please ask again in a minute."
                    : e instanceof DiscordReplies.AttachmentException ? e.getMessage() : "I could not answer right now, please try again later.");
        }
    }

    private void apologise(Interaction interaction, String text) {
        try {
            replies.send(interaction.application(), interaction.token(), text, null, null);
        } catch (RuntimeException e) {
            LOG.error("Discord refused the reply: {}", DiscordReplies.reason(e));
        }
    }

    @PreDestroy void stop() {
        background.shutdownNow();
    }
}
