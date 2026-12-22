package fr.oreostudios.zyra.agent;

import java.util.*;

final class ConversationMemory {
    private static final int MAX_SESSIONS = 1000;
    private static final int MAX_TURNS = 12;
    private static final int MAX_TEXT = 8000;
    private final Map<Session, ArrayDeque<Turn>> sessions = new LinkedHashMap<>(16, .75f, true);

    record Session(UUID customer, UUID conversation) {
        Session {
            Objects.requireNonNull(customer);
            Objects.requireNonNull(conversation);
        }
    }
    /** @param pack   the pack this conversation is working on, or null
     *  @param models the uploaded models it is about, by file name
     *  @param asked  how many times in a row ZYRA asked for details before building, 0 when it is not waiting for any */
    record Turn(String question, String answer, UUID pack, Map<String, UUID> models, int asked) {
        Turn(String question, String answer, UUID pack) {
            this(question, answer, pack, Map.of(), 0);
        }

        Turn {
            Objects.requireNonNull(question);
            Objects.requireNonNull(answer);
            models = Map.copyOf(models);
            if (question.length() > MAX_TEXT || answer.length() > MAX_TEXT)
                throw new IllegalArgumentException("Turn exceeds memory limit");
        }
    }

    synchronized List<Turn> history(Session session) {
        var turns = sessions.get(Objects.requireNonNull(session));
        return turns == null ? List.of() : List.copyOf(turns);
    }

    synchronized void append(Session session, Turn turn) {
        Objects.requireNonNull(session);
        Objects.requireNonNull(turn);
        var turns = sessions.computeIfAbsent(session, ignored -> new ArrayDeque<>());
        turns.addLast(turn);
        while (turns.size() > MAX_TURNS) turns.removeFirst();
        while (sessions.size() > MAX_SESSIONS) sessions.remove(sessions.keySet().iterator().next());
    }

    synchronized void reset(Session session) {
        sessions.remove(Objects.requireNonNull(session));
    }
}
