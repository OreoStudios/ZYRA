# Asset ingestion foundation

AssetIngestion streams uploads into a private quarantine directory using generated UUID filenames.
It enforces a 25 MiB per-file limit, extension allowlist and SHA-256 fingerprinting.
Original bytes are preserved. ZIP files are never extracted here.

This component is not an authenticated upload endpoint and is not connected to Discord yet.
Extension checks do not prove content type or safety. Before accepting real customer uploads:
implement tenant authorization, aggregate quotas, retention, malware/content validation,
safe archive extraction, MinIO storage and authenticated Discord attachment transfer.
Use Discord-provided attachment metadata and a restricted HTTPS downloader with redirect,
host, DNS, timeout and byte-limit controls. Never fetch arbitrary user-supplied URLs.
No customer assets should enter Git.
