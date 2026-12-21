# Local AI engine

Install Ollama and run ollama pull qwen3:8b.
Start the backend with mvn spring-boot:run -Dspring-boot.run.profiles=ai.
POST JSON containing a message string to /api/v1/agent/ask.
Override ZYRA_CHAT_MODEL or OLLAMA_BASE_URL as needed.

The endpoint is loopback-only by default and intended for local development.
Do not expose it publicly before authentication, quotas and request timeouts are implemented.
This phase is stateless and has no CustomiZer source retrieval or pack tools yet.
Mock MVC tests do not require a live model. Live inference must be verified separately.
