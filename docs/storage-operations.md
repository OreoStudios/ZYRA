# Storage operation contracts

ObjectKey creates deterministic customer/workspace/asset keys from UUIDs.
The caller must independently verify ownership; a key prefix is not authorization.
VectorQuery constructs bounded Qdrant search request bodies restricted to reviewed
public knowledge and an exact version. Classification must be trusted server metadata.
These helpers do not execute storage operations. MinIO client wiring, Qdrant request
execution, embedding dimensions, bucket policies and live tests remain pending.
