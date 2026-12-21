package fr.oreostudios.zyra;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.modulith.core.ApplicationModules;

@SpringBootTest
class ZyraApplicationTests {
    @Test
    void contextLoads() {}

    @Test
    void moduleBoundariesAreValid() {
        ApplicationModules.of(ZyraApplication.class).verify();
    }
}
