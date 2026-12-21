package fr.oreostudios.zyra.evaluation;

import java.util.*;

public final class AccuracyEvaluator {
    public record Case(String id, String version, Set<String> approvedReferences,
                       Set<String> requiredReferences, boolean runtimeEvidence) {
        public Case {
            Objects.requireNonNull(id);
            Objects.requireNonNull(version);
            approvedReferences = Set.copyOf(approvedReferences);
            requiredReferences = Set.copyOf(requiredReferences);
            if (!approvedReferences.containsAll(requiredReferences))
                throw new IllegalArgumentException("Invalid evaluation fixture");
        }
    }
    public record Answer(String version, Set<String> references, boolean claimsRuntimeSuccess) {
        public Answer { references = Set.copyOf(references); }
    }
    public record Result(String id, List<String> failures) {
        public Result { failures = List.copyOf(failures); }
        public boolean passed() { return failures.isEmpty(); }
    }
    public record Summary(int total, long passed, double passRate) {}

    public Result evaluate(Case fixture, Answer answer) {
        var failures = new ArrayList<String>();
        if (!fixture.version().equals(answer.version())) failures.add("WRONG_VERSION");
        if (!fixture.approvedReferences().containsAll(answer.references()))
            failures.add("UNSUPPORTED_REFERENCE");
        if (!answer.references().containsAll(fixture.requiredReferences()))
            failures.add("MISSING_REFERENCE");
        if (answer.claimsRuntimeSuccess() && !fixture.runtimeEvidence())
            failures.add("UNVERIFIED_RUNTIME_CLAIM");
        return new Result(fixture.id(), failures);
    }

    public Summary summarize(Collection<Result> results) {
        if (results.isEmpty()) throw new IllegalArgumentException("No evaluation results");
        Set<String> ids = new HashSet<>();
        for (Result result : results)
            if (!ids.add(result.id())) throw new IllegalArgumentException("Duplicate case");
        long passed = results.stream().filter(Result::passed).count();
        return new Summary(results.size(), passed, (double) passed / results.size());
    }
}
