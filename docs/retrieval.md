# Version-aware knowledge retrieval

The initial deterministic lexical retriever ranks approved documents by query token coverage.
It requires an exact target version and returns references and scores. No cross-version fallback.
Only reviewed, customer-facing derived documents may enter the corpus. The ApprovedDocument type
is a contract, not an authorization or sanitization mechanism.

This is a baseline for evaluation, not a complete RAG system.
Remaining work: authenticated ingestion and approval, semantic chunking, Ollama embeddings,
Qdrant persistence and hybrid search, bounded prompt assembly, citation validation,
prompt-injection defenses, agent integration and live evaluation.
No private source or customer data is committed.
