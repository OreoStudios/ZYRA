package fr.oreostudios.zyra.infrastructure;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MinioStorageTest {
    @Test void validatesObjectSize() {
        assertDoesNotThrow(() -> MinioStorage.validate(new byte[]{1}));
        assertThrows(IllegalArgumentException.class, () -> MinioStorage.validate(null));
        assertThrows(IllegalArgumentException.class, () -> MinioStorage.validate(new byte[0]));
        assertThrows(IllegalArgumentException.class, () -> MinioStorage.validate(new byte[25*1024*1024+1]));
    }
}
