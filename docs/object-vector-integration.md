# Vector and object storage integration

QdrantConnection provides a bounded authenticated REST connectivity probe under the
infrastructure runtime profile. It does not create collections or perform vector retrieval.

The optional Maven infrastructure profile includes the MinIO Java SDK (8.5.17).
MinIO client wiring, bucket provisioning, tenant authorization and object operations remain
pending. The SDK dependency is not a working storage integration by itself.

Use trusted operator-supplied URLs and credentials. Do not expose either service publicly.
Live connectivity, SDK resolution, infrastructure profile CI, and integration tests remain
unverified. This branch is stacked on PR 20 and must be retargeted after that PR is merged.
