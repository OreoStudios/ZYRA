package fr.oreostudios.zyra.diagnostics;

import java.util.*;
import java.util.regex.Pattern;

/** Reduces a pasted server log to the lines that explain a failure, with private details masked. */
public final class LogReader {
    private static final int MAX_LINES = 40, MAX_LINE = 400;
    private static final Pattern LOG = Pattern.compile("(?m)^\\s*(\\[\\d{2}:\\d{2}:\\d{2}|\\d{4}-\\d{2}-\\d{2}[ T]\\d{2}:|at [\\w.$/]+\\()|/(WARN|ERROR|INFO)\\]");
    private static final Pattern INTERESTING = Pattern.compile(
            "(?i)/(warn|error|severe)\\]|\\b(warn|error|severe)\\b.*:|exception|caused by:|could not|failed|invalid|missing|unknown|disabling|^\\s*at .*customizer");
    private static final Pattern PREFIX = Pattern.compile("^\\s*\\[\\d[^\\]]*\\]:?\\s*(\\[[^\\]]*\\]:\\s*)?");
    private static final Pattern ADDRESS = Pattern.compile("\\b\\d{1,3}(?:\\.\\d{1,3}){3}(?::\\d+)?\\b");
    private static final Pattern CREDENTIAL = Pattern.compile("(?i)\\b(password|passwd|token|secret|api[_-]?key|authorization)(\\s*[:=]\\s*|\\s+bearer\\s+)\\S+");

    public static boolean isLog(String message) {
        return LOG.matcher(message).results().limit(2).count() == 2;
    }

    /** Distinct problem lines in order. Repeats are common in server logs and add nothing. */
    public static List<String> problems(String log) {
        Set<String> seen = new LinkedHashSet<>();
        for (String line : log.split("\\R")) {
            if (!INTERESTING.matcher(line).find()) continue;
            String clean = mask(PREFIX.matcher(line).replaceFirst("").strip());
            seen.add(clean.length() > MAX_LINE ? clean.substring(0, MAX_LINE) : clean);
            if (seen.size() == MAX_LINES) break;
        }
        return List.copyOf(seen);
    }

    static String mask(String line) {
        return CREDENTIAL.matcher(ADDRESS.matcher(line).replaceAll("<address>")).replaceAll("$1=<hidden>");
    }

    private LogReader() {}
}
