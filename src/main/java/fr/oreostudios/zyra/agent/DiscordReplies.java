package fr.oreostudios.zyra.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.oreostudios.zyra.assets.UploadedModel;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.*;

/** Writes answers into deferred Discord replies or a channel, and reads the log files users attach. */
@Component
@Profile("ai")
class DiscordReplies {
    static final int MESSAGE = 1900, MAX_MESSAGES = 4, MAX_ATTACHMENT = 2_000_000, MAX_MODEL = 10_000_000;

    static final class AttachmentException extends IOException {
        AttachmentException(String message) {
            super(message);
        }
    }

    private static final ObjectMapper JSON = new ObjectMapper();

    private final RestClient client;
    private final String api;
    private final String files;

    DiscordReplies(RestClient.Builder builder, @Value("${zyra.discord.api:https://discord.com/api/v10}") String api,
                   @Value("${zyra.discord.files:https://cdn.discordapp.com}") String files) {
        this.client = builder.build();
        this.api = api;
        this.files = files;
    }

    /** Where an answer goes. replyTo and bot are null for a slash command, whose address already carries its token. */
    record Target(String path, String replyTo, String bot) {
        static Target interaction(String application, String token) {
            return new Target("/webhooks/" + application + "/" + token, null, null);
        }

        static Target message(String channel, String message, String bot) {
            return new Target("/channels/" + channel, message, bot);
        }
    }

    /** @return ids of the messages Discord created, so that replies to them can be recognised */
    List<String> send(Target target, String text, String fileName, byte[] file) {
        String address = api + target.path();
        boolean chat = target.replyTo() != null;
        var parts = split(text);
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) {
            // Mentions stay off: neither a user nor the model may ping a server through the bot.
            Map<String, Object> content = new HashMap<>(Map.of("content", parts.get(i), "allowed_mentions", Map.of("parse", List.of(), "replied_user", chat)));
            if (chat && i == 0) content.put("message_reference", Map.of("message_id", target.replyTo(), "fail_if_not_exists", false));
            boolean last = i == parts.size() - 1;
            var request = client.method(i == 0 && !chat ? HttpMethod.PATCH : HttpMethod.POST)
                    .uri(URI.create(chat ? address + "/messages" : i == 0 ? address + "/messages/@original" : address));
            if (chat) request.header(HttpHeaders.AUTHORIZATION, "Bot " + target.bot());
            if (last && file != null) {
                var form = new LinkedMultiValueMap<String, Object>();
                form.add("payload_json", new HttpEntity<>(content, json()));
                form.add("files[0]", new ByteArrayResource(file) {
                    @Override public String getFilename() {
                        return fileName;
                    }
                });
                request.contentType(MediaType.MULTIPART_FORM_DATA).body(form);
            } else request.contentType(MediaType.APPLICATION_JSON).body(content);
            var sent = request.retrieve().body(byte[].class);
            try {
                String id = sent == null ? "" : JSON.readTree(sent).path("id").asText();
                if (!id.isEmpty()) ids.add(id);
            } catch (IOException e) {
                // The answer arrived. Only a reply to it starts without its history.
            }
        }
        return ids;
    }

    /** Shows "ZYRA is typing" for ten seconds. */
    void typing(Target target) {
        client.post().uri(URI.create(api + target.path() + "/typing")).header(HttpHeaders.AUTHORIZATION, "Bot " + target.bot()).retrieve().toBodilessEntity();
    }

    private static HttpHeaders json() {
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    static boolean isModel(String url) {
        return url != null && url.toLowerCase(Locale.ROOT).matches("[^?]+\\.bbmodel(\\?.*)?");
    }

    UploadedModel model(String name, String url) throws IOException {
        byte[] content = download(url, MAX_MODEL);
        try {
            return UploadedModel.read(name, content);
        } catch (IOException e) {
            throw new AttachmentException(e.getMessage());
        }
    }

    String attachment(String url) throws IOException {
        String text = new String(download(url, MAX_ATTACHMENT), StandardCharsets.UTF_8);
        if (text.indexOf('\0') >= 0) throw new AttachmentException("I can only read text files, for example logs/latest.log.");
        return text;
    }

    /** Only Discord's own file host is ever contacted, whatever address the request names. */
    private byte[] download(String url, int limit) throws IOException {
        if (!url.startsWith(files + "/")) throw new AttachmentException("I can only read files attached to the command.");
        byte[] content = client.get().uri(URI.create(url)).exchange((request, response) -> {
            if (!response.getStatusCode().is2xxSuccessful()) throw new AttachmentException("I could not read the attached file.");
            return response.getBody().readNBytes(limit + 1);
        });
        if (content.length > limit) throw new AttachmentException("The attached file is too large, please attach at most " + limit / 1_000_000 + " MB.");
        return content;
    }

    /** Splits between lines, and closes and reopens a code block that crosses the border. */
    static List<String> split(String text) {
        List<String> parts = new ArrayList<>();
        var part = new StringBuilder();
        boolean code = false;
        for (String line : text.split("\n", -1)) {
            for (int start = 0; start == 0 || start < line.length(); start += MESSAGE - 20) {
                String piece = line.substring(start, Math.min(line.length(), start + MESSAGE - 20));
                if (part.length() + piece.length() + 1 > MESSAGE) {
                    if (parts.size() == MAX_MESSAGES - 1) {
                        parts.add(part + (code ? "```" : "") + "\n(shortened)");
                        return parts;
                    }
                    parts.add(part + (code ? "```" : ""));
                    part.setLength(0);
                    if (code) part.append("```\n");
                }
                part.append(piece).append('\n');
            }
            if (line.strip().startsWith("```")) code = !code;
        }
        parts.add(part.toString());
        return parts;
    }

    /** Client exceptions quote the address, which contains the interaction token. */
    static String reason(Exception e) {
        return e instanceof RestClientResponseException http ? "HTTP " + http.getStatusCode().value()
                : e instanceof RestClientException ? e.getClass().getSimpleName() : e.toString();
    }
}
