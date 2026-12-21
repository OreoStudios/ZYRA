# ZYRA architecture

The Java backend owns orchestration, knowledge retrieval, workspaces and pack validation.
The OWLang/OWCord Discord service is an independent transport adapter.
Ollama inference is private and CPU-compatible. No paid AI API is required.

## Planned modules
- agent: Spring AI orchestration and bounded tool execution
- knowledge: version-aware retrieval from approved source-derived knowledge
- ingestion: repository synchronization and parsing
- assets: safe Blockbench, texture and sound inspection
- workspace: tenant-scoped projects and immutable original assets
- packs: generation, validation, repair and export
- diagnostics: server log analysis
- identity: authentication and licensing
- evaluation: grounded answer and pack correctness tests

## Security boundaries
Never expose raw proprietary source to customer-facing prompts.
Treat uploaded assets and retrieved documents as untrusted data.
Validate pack references and supported mechanics against the target plugin version.
Sandbox server tests without network access or production credentials.
Keep customer data isolated and private. Require explicit approval for publication.

Phase 1 provides only the executable foundation and status endpoint.
