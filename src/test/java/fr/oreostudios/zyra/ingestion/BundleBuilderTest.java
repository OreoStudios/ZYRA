package fr.oreostudios.zyra.ingestion;

import fr.oreostudios.zyra.knowledge.Passage;
import java.nio.file.Path;
import java.time.Duration;
import java.util.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class BundleBuilderTest {
    private final EmbeddingModel model = mock(EmbeddingModel.class);
    private final List<Passage> passages = IntStream.range(0, 40).mapToObj(i -> new Passage("a#" + i, "T", "text " + i, null)).toList();

    private BundleBuilder builder() {
        var builder = new BundleBuilder(new String[0], new String[0], Path.of("unused"), Path.of("unused"), "1", "bge-m3", model);
        builder.retryWait = Duration.ZERO;
        return builder;
    }

    private static EmbeddingResponse response(int size) {
        return new EmbeddingResponse(IntStream.range(0, size).mapToObj(i -> new Embedding(new float[]{i}, i)).toList());
    }

    @Test void continuesAfterAnInterruption() {
        when(model.call(any(EmbeddingRequest.class))).thenReturn(response(32)).thenThrow(new IllegalStateException("no ports")).thenReturn(response(8));
        var embedded = builder().embed(passages);
        assertEquals(40, embedded.size());
        assertTrue(embedded.stream().allMatch(p -> p.vector() != null));
    }

    @Test void doesNotWaitForAModelThatIsNotInstalled() {
        when(model.call(any(EmbeddingRequest.class))).thenThrow(new IllegalStateException("not found"));
        assertThrows(IllegalStateException.class, () -> builder().embed(passages));
        verify(model, times(1)).call(any(EmbeddingRequest.class));
    }
}
