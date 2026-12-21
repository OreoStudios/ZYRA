# Security and privacy boundary

The knowledge boundary selects only reviewed public knowledge and the authenticated customer's
private documents for customer-facing model context. Raw proprietary source and secrets are excluded.
Classification and owner metadata must come from trusted server-side records, never model output or
customer input. Initial context limits are 16 documents, 8000 characters per document and 32000 total.

Private source indexing must produce reviewed, publishable configuration facts in a separate pipeline.
Do not place raw source in customer-facing retrieval collections or model prompts.
Treat all retrieved text as untrusted data. A data label is not a prompt injection defense by itself:
tool authorization, structured output validation and independent access checks remain mandatory.

Do not expose the current prototype publicly. This component is not yet wired to retrieval or agent
endpoints. Authentication, storage isolation, secret scanning, output review, retention/deletion,
audit logging, rate limits and adversarial end-to-end testing remain pending.
Never train models on customer assets or publish packs without explicit customer approval.
