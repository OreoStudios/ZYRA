package fr.oreostudios.zyra.agent;

import com.sun.net.httpserver.HttpServer;
import fr.oreostudios.zyra.generation.PackStore;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.*;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Runs against a local stand-in for Discord. */
class DiscordControllerTest {
    private static final String APP = "123456789", TOKEN = "interaction-token-0123456789", CHANNEL = "55555555";
    private final List<String> received = new CopyOnWriteArrayList<>();
    private final AgentService agent = mock(AgentService.class);
    private final PackStore packs = mock(PackStore.class);
    private final UUID owner = UUID.randomUUID();
    private HttpServer discord;
    private String address;
    private DiscordController controller;

    @BeforeEach void start() throws Exception {
        discord = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        discord.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            received.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + "\n" + exchange.getRequestHeaders().getFirst("Authorization") + "\n" + body);
            byte[] answer = exchange.getRequestURI().getPath().endsWith("big.log") ? new byte[DiscordReplies.MAX_ATTACHMENT + 1]
                    : exchange.getRequestURI().getPath().endsWith(".bbmodel") ? "{\"meta\":{},\"elements\":[{}]}".getBytes()
                    : exchange.getRequestURI().getPath().contains("/files") ? "[WARN]: broken menu".getBytes() : ("{\"id\":\"" + (900000 + received.size()) + "\"}").getBytes();
            exchange.sendResponseHeaders(200, answer.length);
            exchange.getResponseBody().write(answer);
            exchange.close();
        });
        discord.start();
        address = "http://127.0.0.1:" + discord.getAddress().getPort();
        controller = new DiscordController(agent, packs, new DiscordReplies(
                RestClient.builder().requestFactory(new JdkClientHttpRequestFactory()), address, address + "/files"));
    }

    @AfterEach void stop() {
        controller.stop();
        discord.stop(0);
    }

    private void ask(String question, String attachment) {
        controller.answer(owner, new DiscordController.Interaction(APP, TOKEN, CHANNEL, question, attachment));
    }

    private static AgentService.Incoming says(String text) {
        return argThat(incoming -> incoming != null && incoming.text().equals(text));
    }

    private static AgentService.Reply reply(String text, PackStore.Stored pack) {
        return new AgentService.Reply(text, UUID.randomUUID(), List.of(), pack);
    }

    @Test void editsTheDeferredReplyAndAttachesThePack() throws Exception {
        var pack = new PackStore.Stored(UUID.randomUUID(), "fire");
        when(agent.chat(eq(owner), any(), says("make a sword"), isNull())).thenReturn(Optional.of(reply("Done @everyone", pack)));
        when(packs.zip(owner, pack.id())).thenReturn(Optional.of("ZIPDATA".getBytes()));
        ask("make a sword", null);
        assertEquals(1, received.size());
        String request = received.getFirst();
        assertTrue(request.startsWith("PATCH /webhooks/" + APP + "/" + TOKEN + "/messages/@original"), request);
        for (String part : List.of("Done @everyone", "\"parse\":[]", "files[0]", "fire.zip", "ZIPDATA")) assertTrue(request.contains(part), part);
    }

    @Test void readsAnAttachedLogButOnlyFromDiscord() throws Exception {
        when(agent.chat(any(), any(), any(), any())).thenReturn(Optional.of(reply("ok", null)));
        ask("why?", address + "/files/latest.log?ex=1");
        verify(agent).chat(eq(owner), any(), says("why?\n[WARN]: broken menu"), isNull());
        for (String bad : List.of("http://169.254.169.254/latest", address + "/files.evil/x", address + "/files/big.log")) {
            received.clear();
            ask("why?", bad);
            assertTrue(received.getLast().contains("PATCH") && received.stream().noneMatch(r -> r.contains("evil")), bad);
        }
        verify(agent, times(1)).chat(any(), any(), any(), any());
    }

    @Test void keepsOneConversationPerChannelAndReportsFailures() throws Exception {
        var conversations = new ArrayList<UUID>();
        when(agent.chat(any(), any(), any(), any())).thenAnswer(call -> {
            conversations.add(call.getArgument(1));
            throw new AgentService.BusyException();
        });
        ask("a", null);
        ask("b", null);
        assertEquals(conversations.get(0), conversations.get(1));
        assertTrue(received.getLast().contains("busy"));
    }

    @Test void longAnswersKeepTheirCodeBlocks() {
        String text = "Intro\n```yaml\n" + "key: value\n".repeat(300) + "```\nend";
        var parts = DiscordReplies.split(text);
        assertEquals(2, parts.size());
        for (String part : parts) {
            assertTrue(part.length() <= 2000);
            assertEquals(0, (part.split("```", -1).length - 1) % 2, part);
        }
        var many = DiscordReplies.split("x".repeat(50_000));
        assertEquals(DiscordReplies.MAX_MESSAGES, many.size());
        assertTrue(many.stream().allMatch(p -> p.length() <= 2000) && many.getLast().contains("shortened"));
    }

    private static Optional<DiscordMessage> read(String fields) throws Exception {
        return DiscordMessage.of(new com.fasterxml.jackson.databind.ObjectMapper().readTree(
                "{\"id\":\"777777\",\"channel_id\":\"" + CHANNEL + "\",\"author\":{\"id\":\"4\"},\"type\":0,\"content\":\"why?\"" + fields + "}"));
    }

    @Test void listensToPeopleButNotToBotsOrPrivateReplies() throws Exception {
        assertEquals("why?", read("").orElseThrow().text());
        assertTrue(read(",\"type\":19,\"referenced_message\":{\"author\":{\"bot\":true}}").isPresent());
        for (String ignored : List.of(",\"author\":{\"id\":\"4\",\"bot\":true}", ",\"webhook_id\":\"9\"", ",\"type\":7", ",\"content\":\" \"",
                ",\"type\":19,\"referenced_message\":{\"author\":{\"id\":\"5\"}}", ",\"channel_id\":\"../1\""))
            assertTrue(read(ignored).isEmpty(), ignored);
        String files = ",\"content\":\"\",\"attachments\":[{\"filename\":\"a.png\",\"url\":\"u1\"},{\"filename\":\"Latest.LOG\",\"url\":\"u2\"}]";
        assertEquals("u2", read(files).orElseThrow().attachment());
    }

    @Test void repliesToTheMessageInTheChannel() throws Exception {
        var pack = new PackStore.Stored(UUID.randomUUID(), "fire");
        when(packs.zip(owner, pack.id())).thenReturn(Optional.of("ZIPDATA".getBytes()));
        when(agent.chat(eq(owner), any(), says("why?"), any())).thenAnswer(call -> {
            call.getArgument(3, Runnable.class).run();
            for (int i = 0; i < 100 && received.isEmpty(); i++) Thread.sleep(20);
            return Optional.of(reply("Because", pack));
        });
        controller.answer(owner, read("").orElseThrow(), "bot-token");
        assertTrue(received.getFirst().startsWith("POST /channels/" + CHANNEL + "/typing\nBot bot-token"), received.getFirst());
        String request = received.getLast();
        assertTrue(request.startsWith("POST /channels/" + CHANNEL + "/messages\nBot bot-token"), request);
        for (String part : List.of("Because", "\"message_id\":\"777777\"", "\"parse\":[]", "fire.zip", "ZIPDATA")) assertTrue(request.contains(part), part);
    }

    @Test void staysSilentForSmallTalk() throws Exception {
        when(agent.chat(any(), any(), any(), any())).thenReturn(Optional.empty());
        controller.answer(owner, read("").orElseThrow(), "bot-token");
        assertTrue(received.isEmpty());
    }

    @Test void anybodyContinuesAConversationByReplyingWithAModel() throws Exception {
        var conversations = new ArrayList<List<Object>>();
        when(agent.chat(any(), any(), any(), any())).thenAnswer(call -> {
            conversations.add(List.of(call.getArgument(0), call.getArgument(1), call.getArgument(2)));
            return Optional.of(reply("Boss or pet?", null));
        });
        String file = ",\"content\":\"\",\"attachments\":[{\"filename\":\"Venusaur.bbmodel\",\"url\":\"" + address + "/files/Venusaur.bbmodel?ex=1\"}]";
        controller.answer(owner, read(file).orElseThrow(), "bot-token");
        var first = (AgentService.Incoming) conversations.getFirst().get(2);
        assertEquals("venusaur.bbmodel", first.models().getFirst().file());
        assertFalse(first.direct());

        String sent = String.valueOf(900000 + received.size());
        String replied = ",\"type\":19,\"content\":\"boss\",\"referenced_message\":{\"id\":\"%s\",\"content\":\"Boss or pet?\",\"author\":{\"bot\":true}}";
        controller.answer(UUID.randomUUID(), read(replied.formatted(sent)).orElseThrow(), "bot-token");
        assertEquals(conversations.get(0).subList(0, 2), conversations.get(1).subList(0, 2));
        assertTrue(((AgentService.Incoming) conversations.get(1).get(2)).direct());
        assertNull(((AgentService.Incoming) conversations.get(1).get(2)).earlier());

        controller.answer(UUID.randomUUID(), read(replied.formatted("123456")).orElseThrow(), "bot-token");
        assertNotEquals(owner, conversations.get(2).get(0));
        assertEquals("Boss or pet?", ((AgentService.Incoming) conversations.get(2).get(2)).earlier());

        ask("configure it", address + "/files/dragon.bbmodel?ex=1");
        assertEquals("dragon.bbmodel", ((AgentService.Incoming) conversations.get(3).get(2)).models().getFirst().file());
    }
}
