package fr.oreostudios.zyra.evaluation;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class AccuracyEvaluatorTest {
    private final AccuracyEvaluator evaluator = new AccuracyEvaluator();
    private final AccuracyEvaluator.Case fixture = new AccuracyEvaluator.Case(
            "synthetic-1", "v1", Set.of("approved-a", "approved-b"), Set.of("approved-a"), false);

    @Test
    void acceptsGroundedAnswer() {
        assertTrue(evaluator.evaluate(fixture,
                new AccuracyEvaluator.Answer("v1", Set.of("approved-a"), false)).passed());
    }

    @Test
    void detectsUnsupportedReferencesAndFalseClaims() {
        var result = evaluator.evaluate(fixture,
                new AccuracyEvaluator.Answer("v2", Set.of("invented"), true));
        assertEquals(List.of("WRONG_VERSION", "UNSUPPORTED_REFERENCE", "MISSING_REFERENCE",
                "UNVERIFIED_RUNTIME_CLAIM"), result.failures());
    }

    @Test
    void calculatesPassRateAndRejectsDuplicateCases() {
        var good = new AccuracyEvaluator.Result("a", List.of());
        var bad = new AccuracyEvaluator.Result("b", List.of("UNSUPPORTED_REFERENCE"));
        assertEquals(0.5, evaluator.summarize(List.of(good,bad)).passRate());
        assertThrows(IllegalArgumentException.class, () -> evaluator.summarize(List.of(good,good)));
        assertThrows(IllegalArgumentException.class, () -> evaluator.summarize(List.of()));
    }
}
