# Deployment

```sh
cp .env.example .env                                   # fill in ZYRA_API_KEYS
# copy knowledge.jsonl.gz to data/ on the server
docker compose -f compose.ai.yaml up -d --build
docker compose -f compose.ai.yaml exec ollama ollama pull qwen3:8b
docker compose -f compose.ai.yaml exec ollama ollama pull bge-m3   # only if the bundle was indexed with it
```

ZYRA listens on 127.0.0.1:8080, Ollama has no public port. Put HTTPS in front of ZYRA, for example a Coolify domain.
On Coolify, set `ZYRA_KNOWLEDGE_FILE` to the absolute path of the bundle on the server. If the file is missing Docker
creates a folder in its place and ZYRA stops with "No knowledge bundle".

The compose file asks for no GPU. A question takes one short and one long model call, a pack two to four long ones.
Measure that on your server with your model before opening it to customers: on a CPU it can take minutes.
Discord drops an answer that takes longer than 15 minutes.

## OpenAI

Set `ZYRA_PROVIDER=openai` and `OPENAI_API_KEY` in `.env`. No graphics card is needed. Set a monthly budget in the OpenAI
project first: ZYRA limits requests per user, not the total cost.

- Questions, conversations, the lines ZYRA keeps from server logs and pack requests are sent to OpenAI, with the
  documentation passages. Tell your users. `store` is off for every request.
- The source code is not sent by default: ZYRA does not even load `code.jsonl.gz`. With `ZYRA_OPENAI_READS_SOURCE=true`
  up to ten matching code passages go to OpenAI for each question the documentation does not answer.
- The model gets 12 passages instead of 6, because it has no search tool.
- Search by meaning still uses `bge-m3` in Ollama, which is small enough for a CPU. Without it the word search continues alone.

## Updates and backups

Back up the `packs` volume. `compose.yaml` holds PostgreSQL, Redis, Qdrant and MinIO for the prototypes and is not needed.

To update after a CustomiZer release, run `scripts/index.sh`, replace the bundle and restart ZYRA.
