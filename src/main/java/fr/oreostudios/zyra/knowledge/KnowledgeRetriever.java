package fr.oreostudios.zyra.knowledge;

import java.util.*;
import java.util.regex.Pattern;

public final class KnowledgeRetriever {
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}_]+");

    public record ApprovedDocument(String reference, String version, String text) {
        public ApprovedDocument {
            Objects.requireNonNull(reference);
            Objects.requireNonNull(version);
            Objects.requireNonNull(text);
            if (reference.isBlank() || version.isBlank() || text.length() > 16000)
                throw new IllegalArgumentException("Invalid approved document");
        }
    }

    public record Match(ApprovedDocument document, double score) {}

    public List<Match> retrieve(Collection<ApprovedDocument> corpus, String question,
                                String version, int limit) {
        if (version == null || version.isBlank() || limit < 1 || limit > 20)
            throw new IllegalArgumentException("Version and bounded limit required");
        Set<String> query = tokens(question);
        if (query.isEmpty()) return List.of();
        return corpus.stream()
                .filter(document -> version.equals(document.version()))
                .map(document -> new Match(document, score(query, tokens(document.text()))))
                .filter(match -> match.score() > 0)
                .sorted(Comparator.comparingDouble(Match::score).reversed()
                        .thenComparing(match -> match.document().reference()))
                .limit(limit).toList();
    }

    private static Set<String> tokens(String value) {
        Set<String> result = new HashSet<>();
        WORD.matcher(value.toLowerCase(Locale.ROOT)).results()
                .map(match -> match.group()).forEach(result::add);
        return result;
    }

    private static double score(Set<String> query, Set<String> document) {
        return (double) query.stream().filter(document::contains).count() / query.size();
    }
}
