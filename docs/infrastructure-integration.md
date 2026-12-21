# PostgreSQL and Redis integration

The Maven infrastructure profile adds Spring JDBC, PostgreSQL and Spring Data Redis.
Build with mvn -Pinfrastructure package and run with SPRING_PROFILES_ACTIVE=infrastructure.
Both profiles are required for this optional build. Supply credentials via environment variables.
Spring Boot configures the datasource and Redis connection factory; Actuator health can report
their connectivity. The default build remains independent of these services.

For a build containing infrastructure dependencies without the infrastructure runtime profile,
explicitly exclude DataSourceAutoConfiguration or supply a datasource. The existing default
Docker build does not yet include this optional Maven profile.

Live service connectivity, database migrations, durable repositories, Redis-backed memory,
Qdrant and MinIO client integration are still pending. No production deployment is authorized.
