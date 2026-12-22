package fr.oreostudios.zyra.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.*;
import org.springframework.beans.factory.annotation.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Lets in only applications that hold a key, and limits each of their users. Being on localhost is no
 * proof of anything here: behind the reverse proxy every visitor arrives from 127.0.0.1.
 */
@Component
@Profile("ai")
public class ApiKeyFilter extends OncePerRequestFilter {
    static final String KEY = "X-Zyra-Key", USER = "X-Zyra-User";
    private static final int MIN_KEY = 24, MAX_TRACKED = 10_000;
    private static final long HOUR = 3_600_000;

    private record Window(long start, int count) {}

    private final Map<String, byte[]> keys = new LinkedHashMap<>();
    private final Map<UUID, Window> windows = new LinkedHashMap<>(16, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<UUID, Window> eldest) {
            return size() > MAX_TRACKED;
        }
    };
    private final int hourlyLimit;
    private final Clock clock;

    @Autowired
    public ApiKeyFilter(@Value("${zyra.security.api-keys}") List<String> keys, @Value("${zyra.security.requests-per-hour}") int hourlyLimit) {
        this(keys, hourlyLimit, Clock.systemUTC());
    }

    ApiKeyFilter(List<String> configured, int hourlyLimit, Clock clock) {
        for (String entry : configured) {
            String[] parts = entry.split("=", 2);
            if (parts.length != 2 || !parts[0].matches("[a-z0-9-]{1,32}") || parts[1].length() < MIN_KEY)
                throw new IllegalArgumentException("ZYRA_API_KEYS must look like website=<key>,discord=<key> with keys of at least " + MIN_KEY + " characters");
            keys.put(parts[0], digest(parts[1]));
        }
        if (keys.isEmpty()) throw new IllegalArgumentException("ZYRA_API_KEYS is required");
        this.hourlyLimit = hourlyLimit;
        this.clock = clock;
    }

    @Override protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return !path.startsWith("/api/") || path.equals("/api/v1/status");
    }

    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String key = request.getHeader(KEY), user = request.getHeader(USER), authorization = request.getHeader("Authorization");
        // OWLang's native HTTP client can only set this one header: "Zyra <key> <user>".
        if (key == null && authorization != null && authorization.startsWith("Zyra ")) {
            String[] parts = authorization.split(" ");
            if (parts.length == 3) {
                key = parts[1];
                user = parts[2];
            }
        }
        String client = client(key);
        if (client == null) {
            refuse(response, 401, "Unknown API key");
            return;
        }
        if (user == null || !user.matches("[A-Za-z0-9_.-]{1,64}")) {
            refuse(response, 400, USER + " must identify the user");
            return;
        }
        var caller = new Caller(client, user);
        if ("POST".equals(request.getMethod()) && !allow(caller.owner())) {
            response.setHeader("Retry-After", "3600");
            refuse(response, 429, "Hourly limit reached, please try again later");
            return;
        }
        request.setAttribute(Caller.ATTRIBUTE, caller);
        chain.doFilter(request, response);
    }

    /** Every key is compared, so timing does not reveal which client name matched. */
    private String client(String presented) {
        if (presented == null) return null;
        byte[] actual = digest(presented);
        String match = null;
        for (var key : keys.entrySet()) if (MessageDigest.isEqual(key.getValue(), actual)) match = key.getKey();
        return match;
    }

    private boolean allow(UUID owner) {
        long now = clock.millis();
        synchronized (windows) {
            Window window = windows.get(owner);
            if (window == null || now - window.start() >= HOUR) window = new Window(now, 0);
            if (window.count() >= hourlyLimit) return false;
            windows.put(owner, new Window(window.start(), window.count() + 1));
            return true;
        }
    }

    private static void refuse(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"" + message + "\"}");
    }

    private static byte[] digest(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
