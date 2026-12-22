package fr.oreostudios.zyra.agent;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Optional;

/** A chat message somebody wrote for the support, read from Discord's MESSAGE_CREATE event. */
record DiscordMessage(String id, String channel, String text, String attachment) {
    private static final int NORMAL = 0, REPLY = 19;

    /** Empty for bots, webhooks, system messages, and replies from one person to another. */
    static Optional<DiscordMessage> of(JsonNode event) {
        int type = event.path("type").asInt(-1);
        if (event.path("author").path("bot").asBoolean() || event.hasNonNull("webhook_id") || type != NORMAL && type != REPLY) return Optional.empty();
        if (type == REPLY && !event.path("referenced_message").path("author").path("bot").asBoolean()) return Optional.empty();
        String id = event.path("id").asText(), channel = event.path("channel_id").asText();
        if (!id.matches("\\d{5,25}") || !channel.matches("\\d{5,25}")) return Optional.empty();
        String text = event.path("content").asText().strip(), attachment = null;
        for (JsonNode file : event.path("attachments"))
            if (attachment == null && file.path("filename").asText().toLowerCase().matches(".*\\.(log|txt|ya?ml)")) attachment = file.path("url").asText();
        if (text.isEmpty() && attachment == null) return Optional.empty();
        return Optional.of(new DiscordMessage(id, channel, text.isEmpty() ? "What is wrong in this file?" : text, attachment));
    }
}
