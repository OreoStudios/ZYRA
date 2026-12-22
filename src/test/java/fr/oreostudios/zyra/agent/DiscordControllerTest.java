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
            received.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + "\n" + body);
            byte[] answer = exchange.getRequestURI().getPath().endsWith("big.log") ? new byte[DiscordReplies.MAX_ATTACHMENT + 1]
                    : "[WARN]: broken menu".getBytes();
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

    private static AgentService.Reply reply(String text, PackStore.Stored pack) {
        return new AgentService.Reply(text, UUID.randomUUID(), List.of(), pack);
    }

    @Test void editsTheDeferredReplyAndAttachesThePack() throws Exception {
        var pack = new PackStore.Stored(UUID.randomUUID(), "fire");
        when(agent.ask(eq(owner), any(), eq("make a sword"))).thenReturn(reply("Done @everyone", pack));
        when(packs.zip(owner, pack.id())).thenReturn(Optional.of("ZIPDATA".getBytes()));
        ask("make a sword", null);
        assertEquals(1, received.size());
        String request = received.getFirst();
        assertTrue(request.startsWith("PATCH /webhooks/" + APP + "/" + TOKEN + "/messages/@original"), request);
        for (String part : List.of("Done @everyone", "\"parse\":[]", "files[0]", "fire.zip", "ZIPDATA")) assertTrue(request.contains(part), part);
    }

    @Test void readsAnAttachedLogButOnlyFromDiscord() throws Exception {
        when(agent.ask(any(), any(), any())).thenReturn(reply("ok", null));
        ask("why?", address + "/files/latest.log?ex=1");
        verify(agent).ask(eq(owner), any(), eq("why?\n[WARN]: broken menu"));
        for (String bad : List.of("http://169.254.169.254/latest", address + "/files.evil/x", address + "/files/big.log")) {
            received.clear();
            ask("why?", bad);
            assertTrue(received.getLast().contains("PATCH") && received.stream().noneMatch(r -> r.contains("evil")), bad);
        }
        verify(agent, times(1)).ask(any(), any(), any());
    }

    @Test void keepsOneConversationPerChannelAndReportsFailures() throws Exception {
        var conversations = new ArrayList<UUID>();
        when(agent.ask(any(), any(), any())).thenAnswer(call -> {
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
}
