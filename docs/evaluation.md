# Accuracy evaluation foundation

AccuracyEvaluator scores structured answers against trusted, version-specific fixtures.
It detects unsupported or missing references, wrong versions and runtime success claims
without evidence. Results use deterministic failure codes and aggregate case pass rates.
The tests use synthetic references, not actual CustomiZer configuration keys.

This is not a natural-language hallucination detector. Structured answer fields must be
derived from independently validated outputs, not accepted as model self-report.
Real reviewed fixtures, live Ollama evaluation, YAML semantic checks, adversarial privacy
tests, latency measurements and CI quality gates remain pending. No accuracy percentage
for ZYRA has been measured. Keep evaluation fixtures separate from retrieval and training.
