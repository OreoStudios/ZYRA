package fr.oreostudios.zyra;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.core.env.Profiles;

@SpringBootApplication
public class ZyraApplication {
    public static void main(String[] args) {
        var context = SpringApplication.run(ZyraApplication.class, args);
        // Indexing is a batch job, but idle library threads would keep the process alive.
        if (context.getEnvironment().acceptsProfiles(Profiles.of("index"))) System.exit(SpringApplication.exit(context));
    }
}
