package fr.oreostudios.zyra.security;

import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import static org.junit.jupiter.api.Assertions.*;

class ApiKeyFilterTest {
    private static final String KEY = "a".repeat(24), OTHER = "b".repeat(24);
    private Instant now = Instant.EPOCH;
    private final Clock clock = new Clock() {
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    };
    private final ApiKeyFilter filter = new ApiKeyFilter(List.of("website=" + KEY, "discord=" + OTHER), 2, clock);

    private MockHttpServletRequest request(String key, String user) {
        var request = new MockHttpServletRequest("POST", "/api/v1/agent/ask");
        request.setServletPath("/api/v1/agent/ask");
        if (key != null) request.addHeader("X-Zyra-Key", key);
        if (user != null) request.addHeader("X-Zyra-User", user);
        return request;
    }

    private int status(MockHttpServletRequest request) throws Exception {
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response.getStatus();
    }

    @Test void requiresAKeyEvenFromLocalhost() throws Exception {
        assertEquals(401, status(request(null, "1")));
        assertEquals(401, status(request("c".repeat(24), "1")));
        assertEquals(400, status(request(KEY, null)));
        assertEquals(400, status(request(KEY, "../x")));
    }

    @Test void identifiesClientAndUser() throws Exception {
        var website = request(KEY, "1");
        var discord = request(OTHER, "1");
        assertEquals(200, status(website));
        assertEquals(200, status(discord));
        var first = (Caller) website.getAttribute(Caller.ATTRIBUTE);
        assertEquals("website", first.client());
        assertNotEquals(first.owner(), ((Caller) discord.getAttribute(Caller.ATTRIBUTE)).owner());
    }

    @Test void acceptsTheSingleHeaderOfTheDiscordBot() throws Exception {
        var bot = request(null, null);
        bot.addHeader("Authorization", "Zyra " + OTHER + " 7");
        assertEquals(200, status(bot));
        assertEquals(new Caller("discord", "7"), bot.getAttribute(Caller.ATTRIBUTE));
        for (String bad : List.of("Zyra " + KEY, "Bearer " + KEY + " 7", "Zyra wrong 7")) {
            var request = request(null, null);
            request.addHeader("Authorization", bad);
            assertEquals(401, status(request), bad);
        }
    }

    @Test void limitsEachUserPerHour() throws Exception {
        assertEquals(200, status(request(KEY, "1")));
        assertEquals(200, status(request(KEY, "1")));
        assertEquals(429, status(request(KEY, "1")));
        assertEquals(200, status(request(KEY, "2")));
        now = now.plus(Duration.ofHours(1));
        assertEquals(200, status(request(KEY, "1")));
    }

    @Test void refusesWeakOrMissingKeys() {
        assertThrows(IllegalArgumentException.class, () -> new ApiKeyFilter(List.of(), 1, clock));
        assertThrows(IllegalArgumentException.class, () -> new ApiKeyFilter(List.of("website=short"), 1, clock));
    }
}
