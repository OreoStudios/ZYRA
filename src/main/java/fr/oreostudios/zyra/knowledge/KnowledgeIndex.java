package fr.oreostudios.zyra.knowledge;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Hybrid search held in memory: BM25 finds exact configuration keys, vectors find paraphrases and
 * other languages. Both rankings are merged by reciprocal rank, so their scores need no calibration.
 */
public final class KnowledgeIndex {
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+(?:[_-][\\p{L}\\p{N}]+)*");
    private static final Pattern CAMEL = Pattern.compile("\\b[A-Za-z]+[a-z0-9][A-Z]\\w*");
    private static final double K1 = 1.2, B = 0.75;
    private static final int TITLE_WEIGHT = 3, CANDIDATES = 40, RANK_OFFSET = 60;

    private record Posting(int passage, int frequency) {}

    private final List<Passage> passages;
    private final Map<String, List<Posting>> postings = new HashMap<>();
    private final int[] lengths;
    private final double averageLength;

    public KnowledgeIndex(List<Passage> passages) {
        this.passages = List.copyOf(passages);
        lengths = new int[this.passages.size()];
        long total = 0;
        for (int i = 0; i < lengths.length; i++) {
            Map<String, Integer> counts = new HashMap<>();
            for (String token : tokens(this.passages.get(i).text())) counts.merge(token, 1, Integer::sum);
            for (String token : tokens(this.passages.get(i).title())) counts.merge(token, TITLE_WEIGHT, Integer::sum);
            for (var count : counts.entrySet()) {
                postings.computeIfAbsent(count.getKey(), k -> new ArrayList<>()).add(new Posting(i, count.getValue()));
                lengths[i] += count.getValue();
            }
            total += lengths[i];
        }
        averageLength = lengths.length == 0 ? 1 : Math.max(1, (double) total / lengths.length);
    }

    public int size() {
        return passages.size();
    }

    /**
     * @param queries phrasings of one question. Each is ranked on its own, so English keywords are not
     *                drowned by the filler words of a French question
     * @param vector  the embedded question, or null for a purely lexical search
     */
    public List<Passage> search(List<String> queries, float[] vector, int limit) {
        if (limit < 1 || limit > 20) throw new IllegalArgumentException("Limit must be 1 to 20");
        Map<Integer, Double> merged = new HashMap<>();
        for (String query : queries) merge(merged, lexical(query));
        if (vector != null) merge(merged, semantic(vector));
        return top(merged, limit).stream().map(passages::get).toList();
    }

    private Map<Integer, Double> lexical(String question) {
        Map<Integer, Double> scores = new HashMap<>();
        for (String token : new HashSet<>(tokens(question))) {
            var found = postings.getOrDefault(token, List.of());
            double idf = Math.log(1 + (passages.size() - found.size() + 0.5) / (found.size() + 0.5));
            for (Posting posting : found) {
                double norm = K1 * (1 - B + B * lengths[posting.passage()] / averageLength);
                scores.merge(posting.passage(), idf * posting.frequency() * (K1 + 1) / (posting.frequency() + norm), Double::sum);
            }
        }
        return scores;
    }

    private Map<Integer, Double> semantic(float[] query) {
        Map<Integer, Double> scores = new HashMap<>();
        for (int i = 0; i < passages.size(); i++) {
            float[] candidate = passages.get(i).vector();
            if (candidate != null && candidate.length == query.length) scores.put(i, cosine(query, candidate));
        }
        return scores;
    }

    private static void merge(Map<Integer, Double> merged, Map<Integer, Double> scores) {
        int rank = 0;
        for (int passage : top(scores, CANDIDATES)) merged.merge(passage, 1.0 / (RANK_OFFSET + ++rank), Double::sum);
    }

    private static List<Integer> top(Map<Integer, Double> scores, int limit) {
        return scores.entrySet().stream()
                .sorted(Map.Entry.<Integer, Double>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(limit).map(Map.Entry::getKey).toList();
    }

    private static double cosine(float[] a, float[] b) {
        double dot = 0, left = 0, right = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            left += a[i] * a[i];
            right += b[i] * b[i];
        }
        return left == 0 || right == 0 ? 0 : dot / Math.sqrt(left * right);
    }

    /** Accents are dropped, and {@code sit_height} is indexed whole and as {@code sit} and {@code height}, like {@code sitHeight}. */
    static List<String> tokens(String value) {
        String plain = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        WORD.matcher(plain).results().forEach(match -> {
            String word = match.group();
            result.add(stem(word));
            String[] parts = word.split("[_-]");
            if (parts.length > 1) for (String part : parts) result.add(stem(part));
        });
        CAMEL.matcher(value).results().forEach(match -> {
            for (String part : match.group().split("(?<=[a-z0-9])(?=[A-Z])")) result.add(stem(part.toLowerCase(Locale.ROOT)));
        });
        return result;
    }

    private static String stem(String word) {
        return word.length() > 3 && word.endsWith("s") && !word.endsWith("ss") ? word.substring(0, word.length() - 1) : word;
    }
}
