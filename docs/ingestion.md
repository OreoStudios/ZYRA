# Source ingestion

Phase 4 introduces a local source scanner for trusted, immutable repository checkouts.
It returns source-relative paths, caller-supplied revision labels, SHA-256 hashes and text.
Supported extensions: Java, YAML, JSON and Markdown.

The scanner excludes common sensitive filenames, hidden paths, generated output and symlink files.
Filename filtering is not secret detection. Never send raw documents to a customer-facing model.
Use a dedicated read-only checkout with an approved content policy and a separate private processing environment.

Remaining work: identify the actual CustomiZer repository and approved paths, resolve and verify Git revisions, implement Git synchronization, semantic Java/YAML parsing, secret scanning, incremental indexing, chunking, durable vector storage and retrieval tests.
No proprietary source is included in this repository.
