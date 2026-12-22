package fr.oreostudios.zyra.agent;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;

/**
 * A chat message somebody wrote for the support, read from Discord's MESSAGE_CREATE event.
 *
 * @param models      addresses of attached Blockbench models by file name
 * @param repliedTo   id of the bot message this replies to, or null
 * @param repliedText what that message said
 */
record DiscordMessage(String id, String channel, String text, String attachment, Map<String, String> models, String repliedTo, String repliedText) {
    private static final int MAX_MODELS = 4;
    private static final int NORMAL = 0, REPLY = 19;

    /** Empty for bots, webhooks, system messages, and replies from one person to another. */
    static Optional<DiscordMessage> of(JsonNode event) {
        int type = event.path("type").asInt(-1);
        if (event.path("author").path("bot").asBoolean() || event.hasNonNull("webhook_id") || type != NORMAL && type != REPLY) return Optional.empty();
        if (type == REPLY && !event.path("referenced_message").path("author").path("bot").asBoolean()) return Optional.empty();
        String id = event.path("id").asText(), channel = event.path("channel_id").asText();
        if (!id.matches("\\d{5,25}") || !channel.matches("\\d{5,25}")) return Optional.empty();
        String text = event.path("content").asText().strip(), attachment = null;
        var models = new LinkedHashMap<String, String>();
        for (JsonNode file : event.path("attachments"))
            if (file.path("filename").asText().toLowerCase().endsWith(".bbmodel") && models.size() < MAX_MODELS) models.put(file.path("filename").asText(), file.path("url").asText());
        for (JsonNode file : event.path("attachments"))
            if (attachment == null && file.path("filename").asText().toLowerCase().matches(".*\\.(log|txt|ya?ml)")) attachment = file.path("url").asText();
        if (text.isEmpty() && attachment == null && models.isEmpty()) return Optional.empty();
        if (text.isEmpty()) text = models.isEmpty() ? "What is wrong in this file?" : "Please configure this model for me.";
        JsonNode replied = type == REPLY ? event.path("referenced_message") : null;
        return Optional.of(new DiscordMessage(id, channel, text, attachment, models, replied == null ? null : replied.path("id").asText(null),
                replied == null ? null : replied.path("content").asText()));
    }
}
