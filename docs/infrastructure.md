# Local infrastructure

Copy .env.example to .env and supply unique strong credentials.
Run docker compose up -d. Ports bind only to localhost.
Export the same environment variables before starting the backend with the infrastructure profile.

PostgreSQL and Redis are persistent; Qdrant and MinIO use dedicated volumes.
For production use private networking, TLS, backups and scoped service credentials.
Do not expose MinIO root credentials to customers.
The profile establishes configuration only; client wiring, migrations and integration tests remain required before production.
