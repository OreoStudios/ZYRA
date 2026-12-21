# Live infrastructure smoke tests

Use disposable services only. Create a private disposable MinIO bucket and supply
ZYRA_TEST_BUCKET, ZYRA_JDBC_URL, ZYRA_DB_USER, POSTGRES_PASSWORD,
ZYRA_QDRANT_URL, QDRANT_API_KEY, ZYRA_MINIO_URL, MINIO_ACCESS_KEY and MINIO_SECRET_KEY.
Run:

    ZYRA_LIVE_TESTS=true mvn -Pinfrastructure -Dtest=LiveInfrastructureTest verify

Tests check PostgreSQL SELECT 1, Qdrant connectivity and MinIO byte round-trip.
The MinIO test leaves a randomly named object; destroy the disposable bucket afterwards.
Redis testing and automated service provisioning are not yet implemented.
Default CI skips this opt-in class; a green default build is not live verification.
Never point this test at production.
