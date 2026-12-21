# Persistent workspace foundation

WorkspaceStore persists project metadata as JSON with atomic replacement on a local filesystem.
Each workspace has a generated UUID, owner UUID, name, ordered asset and revision references.
Duplicate references are ignored; each list is capped at 1000 entries.

This is a single-process prototype using a trusted private directory, not a production database.
Owner IDs must originate from authenticated server-side identity. Asset and revision ownership
must be independently verified before attaching references. No asset bytes are modified.
The store does not yet implement actual revision artifacts, listing, deletion, quotas,
cross-process locking, PostgreSQL migrations, MinIO integration or Discord session binding.
Do not expose it directly to untrusted callers. Filesystem atomic move support is required.
