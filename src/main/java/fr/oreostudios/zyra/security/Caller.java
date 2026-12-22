package fr.oreostudios.zyra.security;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Who is asking: a trusted client application (website, Discord bot) and the user it authenticated.
 * The same user name from two clients is two owners, because neither client vouches for the other.
 */
public record Caller(String client, String user) {
    public static final String ATTRIBUTE = "zyra.caller";

    public UUID owner() {
        return UUID.nameUUIDFromBytes((client + ":" + user).getBytes(StandardCharsets.UTF_8));
    }
}
