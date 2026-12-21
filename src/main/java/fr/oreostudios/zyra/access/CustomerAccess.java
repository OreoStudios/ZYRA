package fr.oreostudios.zyra.access;

import java.time.*;
import java.util.*;

public final class CustomerAccess {
    public record License(UUID owner, String product, boolean revoked, Instant expiresAt) {}
    public interface Directory {
        Optional<UUID> verifiedCustomer(String discordId);
        Optional<License> license(UUID customer);
    }
    private final Directory directory;
    private final Clock clock;
    public CustomerAccess(Directory directory, Clock clock) {
        this.directory = Objects.requireNonNull(directory);
        this.clock = Objects.requireNonNull(clock);
    }
    public UUID authorize(String authenticatedDiscordId) {
        if (authenticatedDiscordId == null || !authenticatedDiscordId.matches("[1-9][0-9]{16,19}"))
            throw denied();
        try {
            UUID customer = directory.verifiedCustomer(authenticatedDiscordId).orElseThrow(CustomerAccess::denied);
            License license = directory.license(customer).orElseThrow(CustomerAccess::denied);
            if (!customer.equals(license.owner()) || !"customizer".equals(license.product())
                    || license.revoked() || (license.expiresAt() != null
                    && !clock.instant().isBefore(license.expiresAt()))) throw denied();
            return customer;
        } catch (RuntimeException e) {
            throw denied();
        }
    }
    private static SecurityException denied() {
        return new SecurityException("Customer access unavailable");
    }
}
