package fr.oreostudios.zyra.diagnostics;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LogReaderTest {
    private static final String LOG = """
            [10:00:00 INFO]: Done (5.1s)!
            [10:00:01 WARN]: [CustomiZer] Texture missing: ruby.png
            [10:00:02 WARN]: [CustomiZer] Texture missing: ruby.png
            [10:00:03 ERROR]: Could not connect to 10.0.0.7:3306 password=hunter2
            java.io.IOException: broken
            \tat fr.elias.customiZer.Loader.load(Loader.java:5)
            \tat java.base/java.lang.Thread.run(Thread.java:1)
            """;

    @Test void keepsDistinctProblemsAndMasksPrivateDetails() {
        assertEquals(List.of("[CustomiZer] Texture missing: ruby.png", "Could not connect to <address> password=<hidden>",
                "java.io.IOException: broken", "at fr.elias.customiZer.Loader.load(Loader.java:5)"), LogReader.problems(LOG));
    }

    @Test void recognisesLogsOnly() {
        assertTrue(LogReader.isLog(LOG));
        assertFalse(LogReader.isLog("Why does my menu say error when I open it?"));
    }
}
