# Native MinIO storage

The native SDK is now a regular dependency so the storage component compiles in the default build.
The infrastructure runtime profile enables the client. Configure the existing MinIO credentials
and provision a private zyra-assets bucket (or override zyra.infrastructure.minio-bucket).
Uploads and downloads use customer-scoped UUID keys and a 25 MiB limit. No public URLs are issued.
This internal component assumes trusted callers verify ownership; it does not enforce authorization.
Uploads can overwrite existing keys; immutable writes and bucket policy enforcement remain pending.
No live service tests have been run. CI must verify SDK resolution and compilation.
