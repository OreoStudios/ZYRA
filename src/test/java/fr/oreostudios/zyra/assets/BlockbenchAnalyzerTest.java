package fr.oreostudios.zyra.assets;

import org.junit.jupiter.api.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;

class BlockbenchAnalyzerTest {
    private BlockbenchAnalyzer.Model parse(String json) throws IOException {
        return new BlockbenchAnalyzer().analyze(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void extractsModelMetadata() throws Exception {
        var model = parse("""
                {"meta":{"model_format":"free"},"name":"dragon",
                "resolution":{"width":64,"height":64},
                "outliner":[{"name":"body","uuid":"body-id","children":[
                  {"name":"wing","uuid":"wing-id","children":["cube-id"]}]}],
                "elements":[{"name":"cube","uuid":"cube-id","type":"cube"}],
                "animations":[{"name":"fly","uuid":"fly-id","length":2.5,"loop":"loop"}],
                "textures":[{"name":"dragon.png","uuid":"texture-id","id":"0"}]}
                """);
        assertEquals("dragon", model.name());
        assertEquals(64, model.width());
        assertEquals("body-id", model.groups().get(1).parentUuid());
        assertEquals("cube-id", model.geometry().getFirst().uuid());
        assertEquals("fly", model.animations().getFirst().name());
        assertEquals(2.5, model.animations().getFirst().seconds());
        assertEquals("dragon.png", model.textures().getFirst().name());
    }

    @Test
    void rejectsMalformedModels() {
        assertThrows(IOException.class, () -> parse("{}"));
        assertThrows(IOException.class, () -> parse("{"));
        assertThrows(IOException.class, () -> parse("{\"meta\":{},\"animations\":{}}"));
        assertThrows(IOException.class, () -> parse("{\"meta\":{},\"animations\":[{\"length\":-1}]}"));
    }
}
