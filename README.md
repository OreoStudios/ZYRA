# ZYRA

The CustomiZer support agent by Oreo Studios. It answers questions, reads server logs, builds packs and checks them.
It runs on your own machine with Ollama for free, or with a paid OpenAI model if you choose that.

- **Answers** come from the documentation, example packs, and the configuration keys and messages of one exact release.
- **Packs** (items, swords, armor, blocks, furniture, cosmetics, creatures, companions, backpacks, menus) are built and
  checked by code. The model only decides what goes in them.
- **Clients**: an HTTP API for the website, a `/ask` command for Discord, and a test page at `/`.

Java 21, Spring Boot, Spring Modulith, Spring AI. The Discord bot is native OWLang on OWCord.

Never commit proprietary CustomiZer source, the knowledge bundle, credentials or customer assets.

## Run it

```sh
mvn verify
scripts/index.sh /path/to/CustomiZer /path/to/public/html/docs   # writes data/knowledge.jsonl.gz and data/code.jsonl.gz
ollama pull qwen3:8b
ZYRA_API_KEYS=website=$(openssl rand -hex 24) java -jar target/zyra-0.1.0-SNAPSHOT.jar --spring.profiles.active=ai
```

Then open http://localhost:8080 and paste the key. Search works by keywords out of the box. For search by meaning,
run `ollama pull bge-m3` before indexing.

To use OpenAI, put `ZYRA_PROVIDER=openai` and `OPENAI_API_KEY=...` in a file named `.env` next to `pom.xml` (Git ignores it).
See [deployment](docs/deployment.md#openai).

## Documentation

[API](docs/api.md) · [Knowledge](docs/knowledge.md) · [Packs](docs/packs.md) · [Architecture](docs/architecture.md) ·
[Security](docs/security.md) · [Deployment](docs/deployment.md) · [Discord bot](discord-bot/README.md)
