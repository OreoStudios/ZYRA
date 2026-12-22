package fr.oreostudios.zyra.ingestion;

import fr.oreostudios.zyra.knowledge.*;
import java.nio.file.*;
import java.util.*;
import org.slf4j.*;
import org.springframework.ai.embedding.*;
import org.springframework.ai.ollama.api.OllamaEmbeddingOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Run once per CustomiZer release, on the machine that holds the checkout: writes the bundle and exits. */
@Component
@Profile("index")
class BundleBuilder implements ApplicationRunner {
    private static final Logger LOG = LoggerFactory.getLogger(BundleBuilder.class);
    private static final int BATCH = 32, ATTEMPTS = 5;
    private final List<Path> published;
    private final List<Path> source;
    private final Path output;
    private final Path codeOutput;
    private final String version;
    private final String embeddingModel;
    private final EmbeddingModel embeddings;
    java.time.Duration retryWait = java.time.Duration.ofSeconds(45);

    BundleBuilder(@Value("${zyra.index.published}") String[] published, @Value("${zyra.index.source}") String[] source,
                  @Value("${zyra.knowledge.bundle}") Path output, @Value("${zyra.knowledge.code}") Path codeOutput, @Value("${zyra.index.version}") String version,
                  @Value("${zyra.knowledge.embedding-model}") String embeddingModel, EmbeddingModel embeddings) {
        this.published = paths(published);
        this.source = paths(source);
        this.output = output;
        this.codeOutput = codeOutput;
        this.version = version;
        this.embeddingModel = embeddingModel;
        this.embeddings = embeddings;
    }

    private static List<Path> paths(String[] values) {
        return Arrays.stream(values).map(String::strip).filter(v -> !v.isEmpty()).map(Path::of).toList();
    }

    @Override public void run(ApplicationArguments arguments) throws Exception {
        var passages = collect(published, source, version);
        String model = embeddingModel;
        if (!model.isBlank()) {
            try {
                passages = embed(passages);
            } catch (RuntimeException e) {
                LOG.warn("Embedding model {} failed ({}). Writing a lexical bundle; run `ollama pull {}` and index again for hybrid search.",
                        model, e.getMessage(), model);
                model = "";
            }
        }
        new KnowledgeBundle(version, model, passages).write(output);
        LOG.info("Wrote {} passages for CustomiZer {} to {}", passages.size(), version, output.toAbsolutePath());
        var code = code(source, version);
        if (code.isEmpty()) return;
        // The documentation was just embedded with the same model, so it is known to work.
        new KnowledgeBundle(version, model, model.isBlank() ? code : embed(code)).write(codeOutput);
        LOG.info("Wrote {} private code passages to {}", code.size(), codeOutput.toAbsolutePath());
    }

    /** The code itself, in a file of its own: only the code reader opens it. */
    static List<Passage> code(List<Path> source, String version) throws java.io.IOException {
        Map<String, Passage> unique = new LinkedHashMap<>();
        for (Path root : source)
            for (var document : new SourceIndexer().scan(root, version))
                if (document.path().endsWith(".java") && !SourceFacts.excluded(document.path()))
                    for (var passage : JavaChunker.split(document.path(), document.content())) keep(unique, passage);
        return List.copyOf(unique.values());
    }

    /** Published files are quoted as they are. Java only reaches this bundle through {@link SourceFacts}. */
    static List<Passage> collect(List<Path> published, List<Path> source, String version) throws java.io.IOException {
        var indexer = new SourceIndexer();
        Map<String, Passage> unique = new LinkedHashMap<>();
        for (Path root : published) {
            String name = root.toRealPath().getFileName().toString();
            if (Files.isRegularFile(root)) {
                for (var passage : DocumentChunker.split(name, Files.readString(root))) keep(unique, passage);
                continue;
            }
            for (var document : indexer.scan(root, version))
                if (!document.path().endsWith(".java") && !document.path().endsWith(".json") && !translated(root, document.path()))
                    for (var passage : DocumentChunker.split(name + "/" + document.path(), document.content())) keep(unique, passage);
        }
        for (Path root : source)
            for (var document : indexer.scan(root, version))
                if (document.path().endsWith(".java"))
                    for (var passage : SourceFacts.extract(document.path(), document.content())) keep(unique, passage);
        if (unique.isEmpty()) throw new IllegalStateException("Nothing to index");
        return List.copyOf(unique.values());
    }

    /** Searches run in English, so a translated copy would only push other pages out of the results. */
    private static boolean translated(Path root, String path) {
        String original = path.replaceFirst("-fr\\.html$", ".html");
        return !original.equals(path) && Files.exists(root.resolve(original));
    }

    private static void keep(Map<String, Passage> unique, Passage passage) {
        if (SecretScan.found(passage.text())) LOG.warn("Skipped {}: it looks like it contains a credential", passage.reference());
        else unique.putIfAbsent(passage.title() + "\n" + passage.text(), passage);
    }

    List<Passage> embed(List<Passage> passages) {
        List<Passage> result = new ArrayList<>();
        for (int start = 0; start < passages.size(); start += BATCH) {
            var batch = passages.subList(start, Math.min(passages.size(), start + BATCH));
            var response = call(new EmbeddingRequest(batch.stream().map(p -> p.title() + "\n" + p.text()).toList(),
                    OllamaEmbeddingOptions.builder().model(embeddingModel).build()), start > 0);
            for (int i = 0; i < batch.size(); i++) result.add(batch.get(i).withVector(response.getResults().get(i).getOutput()));
            LOG.info("Embedded {}/{}", result.size(), passages.size());
        }
        return result;
    }

    /**
     * Ollama opens several connections per passage, and Windows runs out of ports after about a thousand until the
     * old ones expire. A model that already worked is worth waiting for, one that never did is not installed.
     */
    private EmbeddingResponse call(EmbeddingRequest request, boolean worked) {
        for (int attempt = 1; ; attempt++) {
            try {
                return embeddings.call(request);
            } catch (RuntimeException e) {
                if (!worked || attempt == ATTEMPTS) throw e;
                LOG.warn("Embedding interrupted, trying again in {} s: {}", retryWait.toSeconds(), e.getMessage());
                try {
                    Thread.sleep(retryWait);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }
}
