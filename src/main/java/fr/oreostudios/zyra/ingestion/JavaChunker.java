package fr.oreostudios.zyra.ingestion;

import fr.oreostudios.zyra.knowledge.Passage;
import java.util.*;
import java.util.regex.*;

/** Cuts a Java file between its members, so that a passage holds whole methods and names them in its title. */
final class JavaChunker {
    private static final int MAX = 3000;
    private static final Pattern METHOD = Pattern.compile("\\b(\\w+)\\s*\\([^;{}]*\\)\\s*(?:throws [\\w., ]+)?\\s*\\{");
    private static final Pattern NOT_A_NAME = Pattern.compile("if|for|while|switch|catch|synchronized|try|return|super|this");
    /** Comments, text blocks, strings and characters: braces inside them do not count. */
    private static final Pattern OPAQUE = Pattern.compile("(?s)/\\*.*?\\*/|//[^\\n]*|\"\"\".*?\"\"\"|\"(?:\\\\.|[^\"\\\\\\n])*\"|'(?:\\\\.|[^'\\\\\\n])+'");

    static List<Passage> split(String path, String java) {
        String code = java.replace("\r", "").replaceAll("(?m)^(package|import) .*\\n", "");
        String type = path.substring(path.lastIndexOf('/') + 1).replaceFirst("\\.java$", "");
        List<Passage> result = new ArrayList<>();
        var part = new StringBuilder();
        for (String member : members(code)) {
            if (part.length() + member.length() > MAX) flush(result, path, type, part);
            if (member.length() <= MAX) {
                part.append(member);
                continue;
            }
            for (String line : member.split("(?<=\\n)")) {
                if (part.length() + line.length() > MAX) flush(result, path, type, part);
                part.append(line, 0, Math.min(line.length(), MAX));
            }
            flush(result, path, type, part);
        }
        flush(result, path, type, part);
        return result;
    }

    /** Everything up to a semicolon or closing brace directly inside the outer type. */
    private static List<String> members(String code) {
        char[] visible = code.toCharArray();
        OPAQUE.matcher(code).results().forEach(m -> Arrays.fill(visible, m.start(), m.end(), ' '));
        List<String> result = new ArrayList<>();
        int depth = 0, start = 0;
        for (int i = 0; i < visible.length; i++) {
            if (visible[i] == '{') depth++;
            else if (visible[i] == '}') depth--;
            if (depth == 1 && (visible[i] == '}' || visible[i] == ';')) {
                result.add(code.substring(start, i + 1));
                start = i + 1;
            }
        }
        result.add(code.substring(start));
        return result;
    }

    private static void flush(List<Passage> result, String path, String type, StringBuilder part) {
        if (!part.toString().isBlank()) {
            Set<String> methods = new LinkedHashSet<>();
            METHOD.matcher(part).results().map(m -> m.group(1)).filter(n -> !NOT_A_NAME.matcher(n).matches()).limit(8).forEach(methods::add);
            result.add(new Passage(path + "#" + (result.size() + 1), type + (methods.isEmpty() ? "" : ": " + String.join(", ", methods)), part.toString().strip(), null));
        }
        part.setLength(0);
    }

    private JavaChunker() {}
}
