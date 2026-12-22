package fr.oreostudios.zyra.agent;

import fr.oreostudios.zyra.knowledge.Passage;
import java.util.*;
import java.util.regex.*;

/** Stops statements and internal names. Text in quotes is a key, command or message, which server owners see anyway. */
class CodeGuard {
    private static final int COPIED_WORDS = 7, MAX_LENGTH = 300;
    private static final Pattern SYNTAX = Pattern.compile(
            "[;{}]|\\w\\(|->|::|==|&&|\\|\\||\\b(?:public|private|protected|static|final|void|instanceof|return)\\s+\\w+[ (]|\\b\\w+\\.java\\b|\\b(?:fr|org|com|net)\\.\\w+\\.\\w+");
    private static final Pattern STRING = Pattern.compile("\"(?:\\\\.|[^\"\\\\\\n])*\"");
    private static final Pattern WORD = Pattern.compile("\\w+");
    private static final Pattern INTERNAL = Pattern.compile("\\b(?:[a-z]+[a-z0-9]*[A-Z]\\w*|[A-Z][a-z0-9]+[A-Z]\\w*|[a-z]\\w*\\.[a-z]\\w*)\\b");

    private final Set<String> copied = new HashSet<>(), names = new HashSet<>();

    CodeGuard(List<Passage> code) {
        for (var passage : code) {
            String visible = STRING.matcher(passage.text()).replaceAll(" \" ");
            copied.addAll(runs(visible));
            for (String text : List.of(visible, passage.title())) INTERNAL.matcher(text).results().forEach(m -> names.add(m.group()));
            STRING.matcher(passage.text()).results().forEach(s -> INTERNAL.matcher(s.group()).results().forEach(m -> names.remove(m.group())));
        }
    }

    boolean allows(String fact) {
        return fact != null && !fact.isBlank() && fact.length() <= MAX_LENGTH && !SYNTAX.matcher(fact).find()
                && INTERNAL.matcher(fact).results().noneMatch(m -> names.contains(m.group()))
                && Collections.disjoint(copied, runs(fact));
    }

    private static Set<String> runs(String text) {
        var words = WORD.matcher(text.toLowerCase(Locale.ROOT)).results().map(MatchResult::group).toList();
        Set<String> result = new HashSet<>();
        for (int i = 0; i + COPIED_WORDS <= words.size(); i++) result.add(String.join(" ", words.subList(i, i + COPIED_WORDS)));
        return result;
    }
}
