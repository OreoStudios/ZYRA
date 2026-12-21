# Pack validation and controlled rebuild

PackValidator inspects generated YAML-only ZIP streams without extracting files.
It enforces path, file count and decompressed size limits, rejects duplicate paths,
uses SnakeYAML safe construction and rejects duplicate mapping keys and non-mapping roots.
Diagnostics contain codes rather than raw parser errors.

The rebuild operation generates a separate replacement from explicitly approved template IDs
and validates it again. It does not mutate the original or infer missing configuration values.

This is structural validation only. It does not verify ZIP central directory consistency,
actual CustomiZer schema, asset references, runtime behavior or arbitrary binary assets.
Semantic validation, repair planning, authorization, approval and workspace integration remain pending.
SnakeYAML is supplied transitively by Spring Boot starter; compilation and tests need CI verification.
