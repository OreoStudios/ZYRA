package fr.oreostudios.zyra.ingestion;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class JavaChunkerTest {
    @Test void keepsMethodsWholeAndNamesThem() {
        String body = "        int x = 1; // } not a brace\n".repeat(50);
        var passages = JavaChunker.split("a/Foo.java", "package a;\nimport b.C;\nclass Foo {\n    String s = \"}\";\n    void one() {\n" + body
                + "    }\n    void two() {\n" + body + "    }\n}\n");
        assertEquals(2, passages.size());
        assertEquals("Foo: one", passages.get(0).title());
        assertEquals("Foo: two", passages.get(1).title());
        assertTrue(passages.get(0).text().endsWith("}") && !passages.get(0).text().contains("import"));
    }

    @Test void cutsAMethodThatIsTooLong() {
        var passages = JavaChunker.split("Foo.java", "class Foo {\n void one() {\n" + "  call();\n".repeat(900) + " }\n}");
        assertTrue(passages.size() > 2);
        assertEquals(900, passages.stream().mapToInt(p -> p.text().split("call\\(\\)", -1).length - 1).sum());
    }
}
