package fr.oreostudios.zyra.agent;

import fr.oreostudios.zyra.knowledge.Passage;
import java.util.*;
import java.util.regex.*;

/** Stops statements and internal names. Text in quotes is a key, command or message, which server owners see anyway. */
class CodeGuard {
    private static final int COPIED_CODE = 7, COPIED_COMMENT = 10, MAX_LENGTH = 300;
    private static final Pattern SYNTAX = Pattern.compile(
            ";\\s*$|[)\\]\"];|[{}]|\\w\\s*[-+*/]?=\\s*\\S|\\w\\(|->|::|==|&&|\\|\\||\\b(?:public|private|protected|static|final|void|instanceof|return)\\s+\\w+[ (]|\\b\\w+\\.java\\b|\\b(?:fr|org|com|net)\\.\\w+\\.\\w+");
    private static final Pattern STRING = Pattern.compile("\"(?:\\\\.|[^\"\\\\\\n])*\"");
    private static final Pattern COMMENT = Pattern.compile("(?s)/\\*.*?\\*/|//[^\\n]*");
    private static final Pattern WORD = Pattern.compile("\\w+");
    private static final Pattern INTERNAL = Pattern.compile("\\b(?:[a-z]+[a-z0-9]*[A-Z]\\w*|[A-Z][a-z0-9]+[A-Z]\\w*|[a-z]\\w*\\.[a-z]\\w*)\\b");

    private final Set<String> copied = new HashSet<>(), names = new HashSet<>();

    CodeGuard(List<Passage> code) {
        for (var passage : code) {
            String visible = STRING.matcher(passage.text()).replaceAll(" \" ");
            copied.addAll(runs(COMMENT.matcher(visible).replaceAll(" "), COPIED_CODE));
            // Comments are plain English, so a true fact easily shares a few words with one.
            COMMENT.matcher(visible).results().forEach(c -> copied.addAll(runs(c.group(), COPIED_COMMENT)));
            for (String text : List.of(visible, passage.title())) INTERNAL.matcher(text).results().forEach(m -> names.add(m.group()));
            STRING.matcher(passage.text()).results().forEach(s -> INTERNAL.matcher(s.group()).results().forEach(m -> names.remove(m.group())));
        }
    }

    boolean allows(String fact) {
        return fact != null && !fact.isBlank() && fact.length() <= MAX_LENGTH && !SYNTAX.matcher(fact).find()
                && INTERNAL.matcher(fact).results().noneMatch(m -> names.contains(m.group()))
                && Collections.disjoint(copied, runs(fact, COPIED_CODE)) && Collections.disjoint(copied, runs(fact, COPIED_COMMENT));
    }

    private static Set<String> runs(String text, int length) {
        var words = WORD.matcher(text.toLowerCase(Locale.ROOT)).results().map(MatchResult::group).toList();
        Set<String> result = new HashSet<>();
        for (int i = 0; i + length <= words.size(); i++) result.add(String.join(" ", words.subList(i, i + length)));
        return result;
    }
}
