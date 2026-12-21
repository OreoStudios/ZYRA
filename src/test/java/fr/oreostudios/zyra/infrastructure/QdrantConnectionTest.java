package fr.oreostudios.zyra.infrastructure;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class QdrantConnectionTest {
    @Test
    void rejectsBlankCredential() {
        assertThrows(IllegalArgumentException.class,
                () -> new QdrantConnection("http://localhost:6333", ""));
    }
}
