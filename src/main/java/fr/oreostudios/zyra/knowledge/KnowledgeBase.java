package fr.oreostudios.zyra.knowledge;

import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import org.slf4j.*;
import org.springframework.ai.embedding.*;
import org.springframework.ai.ollama.api.OllamaEmbeddingOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** Serves the bundle written by the index profile. */
@Service
@Profile("ai")
public class KnowledgeBase {
    private static final Logger LOG = LoggerFactory.getLogger(KnowledgeBase.class);
    private final KnowledgeIndex index;
    private final KnowledgeIndex code;
    private final String version;
    private final String embeddingModel;
    private final EmbeddingModel embeddings;

    public KnowledgeBase(@Value("${zyra.knowledge.bundle}") Path file, @Value("${zyra.knowledge.code}") Path codeFile, @Value("${zyra.model.provider}") String provider,
                         @Value("${zyra.model.openai.reads-source}") boolean sendSource,
                         EmbeddingModel embeddings) throws IOException {
        if (!Files.isRegularFile(file)) throw new IllegalStateException("No knowledge bundle at " + file.toAbsolutePath()
                + ". Build it with the index profile first, see docs/knowledge.md");
        var bundle = KnowledgeBundle.read(file);
        this.index = new KnowledgeIndex(bundle.passages());
        this.version = bundle.version();
        // A hosted model receives what it reads, so without the owner's decision the source is not even loaded.
        var source = ("ollama".equals(provider) || sendSource) && Files.isRegularFile(codeFile) ? KnowledgeBundle.read(codeFile) : null;
        if (source != null && !source.version().equals(version)) {
            LOG.warn("Ignoring the code of CustomiZer {}: the documentation is for {}. Index again", source.version(), version);
            source = null;
        }
        this.code = new KnowledgeIndex(source == null ? List.of() : source.passages());
        this.embeddingModel = bundle.embeddingModel();
        this.embeddings = embeddings;
        LOG.info("Loaded {} passages for CustomiZer {} ({})", index.size(), version,
                embeddingModel.isEmpty() ? "lexical search" : "hybrid search with " + embeddingModel);
        LOG.info(code.size() == 0 ? "No source code loaded, answering from the documentation only" : "Loaded {} private code passages", code.size());
    }

    public String version() {
        return version;
    }

    public int size() {
        return index.size();
    }

    /**
     * @param question the user's own words in any language, compared by meaning
     * @param queries  what to look up word by word in the English documentation
     */
    public List<Passage> search(String question, List<String> queries, int limit) {
        return index.search(queries, embed(question), limit);
    }

    public boolean hasCode() {
        return code.size() > 0;
    }

    /** Private source. Never put it in a prompt that holds a user's message. */
    public List<Passage> code(String question, List<String> queries, int limit) {
        return code.search(queries, hasCode() ? embed(question) : null, limit);
    }

    /** A stopped or missing embedding model lowers recall, it must not take support offline. */
    private float[] embed(String question) {
        if (embeddingModel.isEmpty()) return null;
        try {
            return embeddings.call(new EmbeddingRequest(List.of(question),
                    OllamaEmbeddingOptions.builder().model(embeddingModel).build())).getResult().getOutput();
        } catch (RuntimeException e) {
            LOG.warn("Embedding model {} unavailable, using lexical search: {}", embeddingModel, e.getMessage());
            return null;
        }
    }
}
