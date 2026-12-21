# Deployment foundation

Build with Docker or run a private development AI stack:
```sh
docker compose -f compose.ai.yaml up -d --build
docker compose -f compose.ai.yaml exec ollama ollama pull qwen3:8b
```
No GPU devices are requested. The model download requires network access and sufficient RAM/disk.
The application binds to a loopback host port; Ollama has no published port.
The AI endpoint is still unauthenticated. Do not expose it through Coolify domains or a public proxy.
On a shared host even loopback access requires additional isolation.

For Coolify, prepare a private Docker Compose resource with compose.ai.yaml and no public domain.
Do not enable public ingress until authentication and end-to-end security are verified.
The separate infrastructure compose file is not integrated into this AI stack.
Production persistence, backups, secrets, health/readiness checks, resource sizing, digest-pinned
images, model verification, deployment credentials and live deployment remain pending.
The chosen image tags and expected Maven artifact path require build verification.

CI caches Maven dependencies, cancels superseded runs and retries HTTP 429 failures at most twice
after 60 and 120 seconds. Other build failures are not retried. No tests are skipped.
