package fr.oreostudios.zyra.agent;

import com.fasterxml.jackson.databind.JsonNode;
import fr.oreostudios.zyra.assets.UploadedModel;
import fr.oreostudios.zyra.generation.PackStore;
import fr.oreostudios.zyra.security.Caller;
import jakarta.annotation.PreDestroy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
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
    private static final int MAX_TOPICS = 5000;
    /** Which conversation a message of ZYRA belongs to, so that anybody in the channel can go on with it by replying. */
    private record Topic(String channel, UUID owner, UUID conversation) {}
    private final Map<String, Topic> topics = Collections.synchronizedMap(new LinkedHashMap<>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Topic> eldest) {
            return size() > MAX_TOPICS;
        }
    });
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
        boolean model = DiscordReplies.isModel(interaction.attachment());
        String path = model ? interaction.attachment().replaceFirst("\\?.*", "") : "";
        respond(topic(owner, interaction.channel()), interaction.question(), model ? null : interaction.attachment(),
                model ? Map.of(path.substring(path.lastIndexOf('/') + 1), interaction.attachment()) : Map.of(), false, null,
                DiscordReplies.Target.interaction(interaction.application(), interaction.token()), null);
    }

    void answer(UUID owner, DiscordMessage message, String bot) {
        var target = DiscordReplies.Target.message(message.channel(), message.id(), bot);
        var typing = new CompletableFuture<Future<?>>();
        try {
            var known = message.repliedTo() == null ? null : topics.get(message.repliedTo());
            var topic = known != null && known.channel().equals(message.channel()) ? known : topic(owner, message.channel());
            respond(topic, message.text(), message.attachment(), message.models(), message.repliedTo() != null,
                    // Without the conversation, for example after a restart, the message itself is all there is to go on.
                    known == null ? message.repliedText() : null, target, () -> typing.complete(background.submit(() -> type(target))));
        } finally {
            if (typing.isDone()) typing.join().cancel(true);
        }
    }

    /** @param accepted null for a command, which always gets an answer. In a chat it runs once the message turns out to need one. */
    private void respond(Topic topic, String question, String attachment, Map<String, String> files, boolean direct, String earlier,
                         DiscordReplies.Target target, Runnable accepted) {
        try {
            if (attachment != null && !attachment.isBlank()) question += "\n" + replies.attachment(attachment);
            List<UploadedModel> models = new ArrayList<>();
            for (var file : files.entrySet()) models.add(replies.model(file.getKey(), file.getValue()));
            var reply = agent.chat(topic.owner(), topic.conversation(), new AgentService.Incoming(question, models, direct, earlier), accepted).orElse(null);
            if (reply == null) return;
            byte[] zip = reply.pack() == null ? null : packs.zip(topic.owner(), reply.pack().id()).orElse(null);
            for (String id : replies.send(target, reply.message(), zip == null ? null : reply.pack().name() + ".zip", zip)) topics.put(id, topic);
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            LOG.error("Could not answer a Discord question: {}", DiscordReplies.reason(e));
            apologise(target, e instanceof AgentService.BusyException ? "I am busy right now, please ask again in a minute."
                    : e instanceof DiscordReplies.AttachmentException ? e.getMessage() : "I could not answer right now, please try again later.");
        }
    }

    /** One conversation per user and channel, so "make it stronger" works without replying to anything. */
    private static Topic topic(UUID owner, String channel) {
        return new Topic(channel, owner, UUID.nameUUIDFromBytes(channel.getBytes(StandardCharsets.UTF_8)));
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
