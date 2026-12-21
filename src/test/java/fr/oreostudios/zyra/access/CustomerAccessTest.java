package fr.oreostudios.zyra.access;

import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class CustomerAccessTest {
    private final UUID customer = UUID.randomUUID();
    private final Instant now = Instant.parse("2026-12-21T00:00:00Z");
    private final String discord = "123456789012345678";
    private CustomerAccess access(CustomerAccess.License license) {
        return new CustomerAccess(new CustomerAccess.Directory() {
            public Optional<UUID> verifiedCustomer(String id) {
                return discord.equals(id) ? Optional.of(customer) : Optional.empty();
            }
            public Optional<CustomerAccess.License> license(UUID id) {
                return Optional.ofNullable(license);
            }
        }, Clock.fixed(now, ZoneOffset.UTC));
    }
    @Test
    void acceptsLifetimeAndActiveLicenses() {
        assertEquals(customer, access(new CustomerAccess.License(customer,"customizer",false,null)).authorize(discord));
        assertEquals(customer, access(new CustomerAccess.License(customer,"customizer",false,now.plusSeconds(1))).authorize(discord));
    }
    @Test
    void deniesMissingExpiredRevokedOrForeignLicenses() {
        assertThrows(SecurityException.class, () -> access(null).authorize(discord));
        assertThrows(SecurityException.class, () -> access(new CustomerAccess.License(customer,"customizer",false,now)).authorize(discord));
        assertThrows(SecurityException.class, () -> access(new CustomerAccess.License(customer,"customizer",true,null)).authorize(discord));
        assertThrows(SecurityException.class, () -> access(new CustomerAccess.License(UUID.randomUUID(),"customizer",false,null)).authorize(discord));
        assertThrows(SecurityException.class, () -> access(new CustomerAccess.License(customer,"other",false,null)).authorize(discord));
    }
    @Test
    void deniesUnavailableDirectory() {
        var access = new CustomerAccess(new CustomerAccess.Directory() {
            public Optional<UUID> verifiedCustomer(String id) { throw new IllegalStateException(); }
            public Optional<CustomerAccess.License> license(UUID id) { return Optional.empty(); }
        }, Clock.fixed(now, ZoneOffset.UTC));
        assertThrows(SecurityException.class, () -> access.authorize(discord));
    }
}
